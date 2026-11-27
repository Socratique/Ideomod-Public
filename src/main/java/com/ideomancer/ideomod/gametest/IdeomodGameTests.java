package com.ideomancer.ideomod.gametest;

import com.ideomancer.ideomod.Ideomod;
import com.ideomancer.ideomod.config.IdeomodConfig;
import com.ideomancer.ideomod.block.HollowstoneBlock;
import com.ideomancer.ideomod.block.piston.AbstractRangedPistonBlock;
import com.ideomancer.ideomod.block.frame.FramedBlock;
import com.ideomancer.ideomod.block.frame.FramedBlockEntity;
import com.ideomancer.ideomod.block.machine.MachineFrameBlock;
import com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity;
import com.ideomancer.ideomod.block.machine.MachineFluidPipeBlockEntity;
import com.ideomancer.ideomod.block.machine.MachineFluidPipeBlock;
import com.ideomancer.ideomod.block.machine.FluidType;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.ideomancer.ideomod.block.machine.MachineRedstoneHelper;
import com.ideomancer.ideomod.block.frame.FrameBlock;
import com.ideomancer.ideomod.block.machine.MachinePulserBlock;
import com.ideomancer.ideomod.registry.ModBlocks;
import com.ideomancer.ideomod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * In-world regression tests for the Known Issues list, run headless by
 * `./gradlew runGameTestServer` (the server places the blocks, ticks the
 * world and reports pass/fail per test). Each test builds its own setup in
 * an empty 7x5x7 template (data/ideomod/structures/empty.nbt).
 *
 * Only active when the gametest namespace "ideomod" is enabled (the
 * gameTestServer run config does this); a normal game never runs them.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
@GameTestHolder(Ideomod.MOD_ID)
@PrefixGameTestTemplate(false)
public class IdeomodGameTests {

    private static final String EMPTY = "empty";
    private static final boolean TRACE = Boolean.getBoolean("ideomod.gametest.trace");

    // ==================== Known Issue #3 ====================

    /**
     * A Conductor strongly powers the solid block it outputs into (so the block
     * can drive a lamp or piston), but redstone dust must not pick that power up
     * through the block — vanilla dust doesn't do that for other dust, and the
     * Conductor is wire.
     *
     *   [redstone block] [Conductor] [stone] [dust]      lamp beside the stone,
     *                       dust touching the Conductor directly (must still light)
     */
    @GameTest(template = EMPTY)
    public static void conductorDoesNotPowerDustThroughBlock(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) {
            for (int z = 0; z <= 3; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        BlockPos stone = new BlockPos(3, 1, 1);
        BlockPos dust = new BlockPos(4, 1, 1);
        BlockPos lamp = new BlockPos(3, 1, 2);
        BlockPos touchingDust = new BlockPos(2, 1, 0);
        helper.setBlock(stone, Blocks.STONE);
        helper.setBlock(touchingDust, Blocks.REDSTONE_WIRE);
        helper.setBlock(dust, Blocks.REDSTONE_WIRE);
        helper.setBlock(lamp, Blocks.REDSTONE_LAMP);
        helper.setBlock(2, 1, 1, ModBlocks.MACHINE_CONDUCTOR.get());
        helper.setBlock(1, 1, 1, Blocks.REDSTONE_BLOCK); // last, so the Conductor sees it

        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(lamp).getValue(RedstoneLampBlock.LIT)) {
                helper.fail("Conductor should still power a lamp through the block", lamp);
                return;
            }
            if (helper.getBlockState(touchingDust).getValue(RedStoneWireBlock.POWER) == 0) {
                helper.fail("Dust touching the Conductor should be powered", touchingDust);
                return;
            }
            int power = helper.getBlockState(dust).getValue(RedStoneWireBlock.POWER);
            if (power != 0) {
                helper.fail("Dust picked up the Conductor's power through a solid block (power " + power + ")", dust);
                return;
            }
            helper.succeed();
        });
    }

    // ==================== Known Issue #4 ====================

    /**
     * A Framed Redstone Block powers its neighbours as soon as it is placed
     * (through the real item placement path), and keeps powering them when a
     * Machine Family block activates its frame.
     *
     *   [lamp] [framed redstone] ... then a Machine Brace on the far side
     */
    @GameTest(template = EMPTY)
    public static void framedRedstonePowersOnPlaceAndActivation(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) {
            for (int z = 0; z <= 3; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        BlockPos lamp = new BlockPos(2, 1, 1);
        BlockPos framed = new BlockPos(3, 1, 1);
        helper.setBlock(lamp, Blocks.REDSTONE_LAMP);

        ItemStack stack = new ItemStack(ModItems.IRON_FRAMED_BLOCK.get());
        FramedBlockEntity.setInnerBlockIdOnStack(stack, new ResourceLocation("minecraft", "redstone_block"));
        Player player = helper.makeMockPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack); // placeAt places what the player holds
        helper.placeAt(player, stack, framed.below(), Direction.UP);

        helper.runAfterDelay(3, () -> {
            if (!(helper.getLevel().getBlockEntity(helper.absolutePos(framed)) instanceof FramedBlockEntity fbe)
                    || !fbe.hasInnerBlock()) {
                helper.fail("Framed block was not placed with its inner block", framed);
                return;
            }
            if (!helper.getBlockState(lamp).getValue(RedstoneLampBlock.LIT)) {
                helper.fail("Lamp not lit right after placing a Framed Redstone Block", lamp);
                return;
            }
            helper.setBlock(4, 1, 1, ModBlocks.MACHINE_BRACE.get()); // activates the frame
        });

        helper.runAfterDelay(8, () -> {
            if (!helper.getBlockState(framed).getValue(FramedBlock.ACTIVE)) {
                helper.fail("Frame did not activate next to a Machine Brace", framed);
                return;
            }
            if (!helper.getBlockState(lamp).getValue(RedstoneLampBlock.LIT)) {
                helper.fail("Lamp went dark after the frame activated", lamp);
                return;
            }
            helper.succeed();
        });
    }

    // ==================== Frames don't carry redstone ====================

    /**
     * Iron and Copper Frames are see-through, like glass: a repeater powering
     * into one must not power the lamp behind it. Control lane: the same with
     * stone, which must light its lamp (proves the repeater points the right way).
     *
     *   [lamp] [frame / stone] [repeater, pointing west] [redstone block]
     */
    @GameTest(template = EMPTY)
    public static void framesDoNotCarryRedstone(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) {
            for (int z = 0; z <= 5; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        BlockState repeater = Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.EAST);
        BlockState[] middles = {
                ModBlocks.IRON_FRAME.get().defaultBlockState(),
                ModBlocks.COPPER_FRAME.get().defaultBlockState(),
                Blocks.STONE.defaultBlockState()};
        for (int lane = 0; lane < 3; lane++) {
            int z = 1 + lane * 2;
            helper.setBlock(1, 1, z, Blocks.REDSTONE_LAMP);
            helper.setBlock(2, 1, z, middles[lane]);
            helper.setBlock(3, 1, z, repeater);
            helper.setBlock(4, 1, z, Blocks.REDSTONE_BLOCK);
        }
        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(new BlockPos(1, 1, 5)).getValue(RedstoneLampBlock.LIT)) {
                helper.fail("Control: stone should carry the repeater's power to the lamp", new BlockPos(1, 1, 5));
                return;
            }
            for (int lane = 0; lane < 2; lane++) {
                BlockPos lamp = new BlockPos(1, 1, 1 + lane * 2);
                if (helper.getBlockState(lamp).getValue(RedstoneLampBlock.LIT)) {
                    helper.fail((lane == 0 ? "Iron" : "Copper") + " Frame carried redstone to the lamp", lamp);
                    return;
                }
            }
            helper.succeed();
        });
    }

    // ==================== Hollowstone fill ====================

    /**
     * Right-clicking empty Hollowstone with a block puts it inside, but only a
     * full cube: a button (or lever, torch, slab...) must be refused.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneTakesOnlyFullBlocks(GameTestHelper helper) {
        BlockPos refuses = new BlockPos(1, 1, 1);
        BlockPos takes = new BlockPos(3, 1, 1);
        helper.setBlock(refuses, ModBlocks.HOLLOW_STONE.get());
        helper.setBlock(takes, ModBlocks.HOLLOW_STONE.get());
        Player player = helper.makeMockPlayer();

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE_BUTTON));
        helper.useBlock(refuses, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.GLOWSTONE));
        helper.useBlock(takes, player);

        helper.runAfterDelay(2, () -> {
            if (helper.getBlockState(refuses).getValue(HollowstoneBlock.FILLED)) {
                helper.fail("Hollowstone took a stone button", refuses);
                return;
            }
            if (!helper.getBlockState(takes).getValue(HollowstoneBlock.FILLED)) {
                helper.fail("Hollowstone refused glowstone", takes);
                return;
            }
            helper.succeed();
        });
    }

    /**
     * Silk Touch keeps a filled Hollowstone's inner block, as framed blocks do: the drop carries it
     * and placing that drop gives the filled block back. Without Silk Touch: shards, no filled item.
     */
    @GameTest(template = EMPTY)
    public static void silkTouchHollowstoneKeepsItsInnerBlock(GameTestHelper helper) {
        BlockPos filled = new BlockPos(1, 1, 1);
        BlockPos placeAt = new BlockPos(3, 1, 1);
        helper.setBlock(filled, ModBlocks.HOLLOW_STONE.get());
        Player player = helper.makeMockPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.GLASS));
        helper.useBlock(filled, player);

        helper.runAfterDelay(2, () -> {
            net.minecraft.server.level.ServerLevel level = helper.getLevel();
            BlockPos abs = helper.absolutePos(filled);
            BlockState state = level.getBlockState(abs);
            ItemStack silk = new ItemStack(Items.DIAMOND_PICKAXE);
            silk.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, 1);

            List<ItemStack> plain = net.minecraft.world.level.block.Block.getDrops(state, level, abs,
                    level.getBlockEntity(abs), null, new ItemStack(Items.DIAMOND_PICKAXE));
            for (ItemStack s : plain) {
                if (s.is(ModItems.HOLLOW_STONE.get())) { helper.fail("mined without Silk Touch, it dropped Hollowstone"); return; }
            }

            List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(state, level, abs,
                    level.getBlockEntity(abs), null, silk);
            if (drops.size() != 1 || !drops.get(0).is(ModItems.HOLLOW_STONE.get())) {
                helper.fail("Silk Touch dropped " + drops); return;
            }
            ItemStack drop = drops.get(0);
            ResourceLocation inner = com.ideomancer.ideomod.block.HollowstoneBlockEntity.getInnerBlockIdFromStack(drop);
            if (!new ResourceLocation("minecraft:glass").equals(inner)) {
                helper.fail("the Silk Touch drop carries " + inner + ", not glass"); return;
            }
            // named after its inner block (checked by key: the server has no mod language file)
            if (!(drop.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents name)
                    || !name.getKey().equals("item.ideomod.hollow_stone.filled")) {
                helper.fail("the drop isn't named after its inner block: " + drop.getHoverName()); return;
            }

            // place the drop: the Hollowstone comes back filled with glass
            player.setItemInHand(InteractionHand.MAIN_HAND, drop.copy());
            BlockPos target = helper.absolutePos(placeAt);
            ((net.minecraft.world.item.BlockItem) drop.getItem()).place(new net.minecraft.world.item.context.BlockPlaceContext(
                    player, InteractionHand.MAIN_HAND, player.getMainHandItem(),
                    new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(target), Direction.UP, target, false)));
            BlockState placed = helper.getBlockState(placeAt);
            if (!placed.is(ModBlocks.HOLLOW_STONE.get()) || !placed.getValue(HollowstoneBlock.FILLED)) {
                helper.fail("placing the drop gave " + placed, placeAt); return;
            }
            if (!(helper.getBlockEntity(placeAt) instanceof com.ideomancer.ideomod.block.HollowstoneBlockEntity be)
                    || be.getInnerBlock() != Blocks.GLASS) {
                helper.fail("the placed Hollowstone isn't holding glass", placeAt); return;
            }
            helper.succeed();
        });
    }

    // ==================== Hollowstone: any full block, placed the way it faces ====================

    /**
     * Blocks that have a block entity in the world go inside Hollowstone too (they were refused
     * until 2026-11-26), and a log as before. One item goes in; the Hollowstone holds the block
     * without giving it a block entity of its own; mined with a pickaxe, the block is left
     * standing the way it was put in, and that block drops the very item that went in.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneTakesFurnaceBarrelAndLogAndGivesThemBack(GameTestHelper helper) {
        Item[] items = {Items.FURNACE, Items.BARREL, Items.OAK_LOG};
        BlockPos[] at = {new BlockPos(1, 1, 1), new BlockPos(3, 1, 1), new BlockPos(5, 1, 1)};
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        Player player = mockPlayer(helper, false);
        look(player, 90f, 0f);   // looking west
        net.minecraftforge.common.util.FakePlayer miner = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        miner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

        for (int i = 0; i < items.length; i++) {
            String what = items[i].toString();
            Block block = ((net.minecraft.world.item.BlockItem) items[i]).getBlock();
            BlockPos abs = helper.absolutePos(at[i]);
            helper.setBlock(at[i], ModBlocks.HOLLOW_STONE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(items[i], 2));
            helper.useBlock(at[i], player, hitOn(helper, at[i], Direction.EAST));

            if (!helper.getBlockState(at[i]).is(ModBlocks.HOLLOW_STONE.get()) || !helper.getBlockState(at[i]).getValue(HollowstoneBlock.FILLED)) {
                helper.fail("Hollowstone refused " + what, at[i]); return;
            }
            if (player.getMainHandItem().getCount() != 1) {
                helper.fail(what + ": putting one in left " + player.getMainHandItem().getCount() + " of 2 in the hand", at[i]); return;
            }
            // the only block entity here is the Hollowstone's own: the block inside has none
            com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, at[i]);
            if (be == null) {
                helper.fail(what + ": the block entity here is " + level.getBlockEntity(abs), at[i]); return;
            }
            BlockState inner = be.getInnerState();
            if (inner == null || !inner.is(block)) {
                helper.fail(what + ": the Hollowstone holds " + inner, at[i]); return;
            }

            // mined with a pickaxe: the inner block is left standing as it was put in
            miner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            miner.gameMode.destroyBlock(abs);
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(abs).inflate(1.5))) {
                if (e.getItem().is(items[i])) { helper.fail(what + ": mining the Hollowstone also dropped a " + what + " item", at[i]); return; }
                e.discard();
            }
            if (level.getBlockState(abs) != inner) {
                helper.fail(what + ": mining left " + level.getBlockState(abs) + " standing, not " + inner, at[i]); return;
            }
            // and that block gives back exactly the item that went in
            List<ItemStack> drops = Block.getDrops(inner, level, abs, level.getBlockEntity(abs), null, new ItemStack(Items.DIAMOND_PICKAXE));
            if (drops.size() != 1 || drops.get(0).getCount() != 1
                    || !ItemStack.isSameItemSameTags(drops.get(0), new ItemStack(items[i]))) {
                helper.fail(what + ": the block left standing drops " + drops, at[i]); return;
            }
        }
        helper.succeed();
    }

    /**
     * The block inside Hollowstone faces the way it would if the player had placed it there: a
     * furnace faces the player, a barrel's top faces the player (up when looking down), a log
     * lies along the axis of the clicked face.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneInnerBlockFacesTheWayItWasPutIn(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        var horizontal = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        var facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
        var axis = net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;

        // {item, yaw, pitch, clicked face} -> the state expected inside
        Object[][] cases = {
                {Items.FURNACE, 90f, 0f, Direction.EAST, Blocks.FURNACE.defaultBlockState().setValue(horizontal, Direction.EAST)},      // looking west
                {Items.FURNACE, 180f, 0f, Direction.SOUTH, Blocks.FURNACE.defaultBlockState().setValue(horizontal, Direction.SOUTH)},   // looking north
                {Items.BARREL, 90f, 0f, Direction.EAST, Blocks.BARREL.defaultBlockState().setValue(facing, Direction.EAST)},            // looking west
                {Items.BARREL, 0f, 90f, Direction.UP, Blocks.BARREL.defaultBlockState().setValue(facing, Direction.UP)},                // looking down
                {Items.OAK_LOG, 0f, 0f, Direction.UP, Blocks.OAK_LOG.defaultBlockState().setValue(axis, Direction.Axis.Y)},
                {Items.OAK_LOG, 0f, 0f, Direction.EAST, Blocks.OAK_LOG.defaultBlockState().setValue(axis, Direction.Axis.X)},
                {Items.OAK_LOG, 0f, 0f, Direction.NORTH, Blocks.OAK_LOG.defaultBlockState().setValue(axis, Direction.Axis.Z)},
        };
        for (int i = 0; i < cases.length; i++) {
            BlockPos pos = new BlockPos(i % 4 * 2, 1 + i / 4 * 2, 1);
            helper.setBlock(pos, ModBlocks.HOLLOW_STONE.get());
            look(player, (Float) cases[i][1], (Float) cases[i][2]);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack((Item) cases[i][0]));
            helper.useBlock(pos, player, hitOn(helper, pos, (Direction) cases[i][3]));

            com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
            BlockState inner = be == null ? null : be.getInnerState();
            if (inner != cases[i][4]) {
                helper.fail("case " + i + " (" + cases[i][0] + ", yaw " + cases[i][1] + ", pitch " + cases[i][2] + ", clicked "
                        + cases[i][3] + "): the Hollowstone holds " + inner + ", expected " + cases[i][4], pos);
                return;
            }
        }
        helper.succeed();
    }

    /**
     * The inner block's state (here a furnace facing east) is kept where the Hollowstone's data
     * goes as a block: the saved block entity and a load of it, and the tag sent to clients.
     *
     * As an item it is not kept: the Silk Touch drop and the pick-block item carry the furnace
     * but not its facing, so they stack with those from a Hollowstone whose furnace faced another
     * way, and the block placed from the drop faces by the placement (the new player), not as
     * it was.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneInnerStateSurvivesSavingAndBeingAnItem(GameTestHelper helper) {
        BlockPos first = new BlockPos(1, 1, 1);
        BlockPos loaded = new BlockPos(3, 1, 1);
        BlockPos placeAt = new BlockPos(5, 1, 1);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockState east = Blocks.FURNACE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        BlockState filledShell = ModBlocks.HOLLOW_STONE.get().defaultBlockState().setValue(HollowstoneBlock.FILLED, true);

        Player player = helper.makeMockPlayer();
        look(player, 90f, 0f);   // looking west: the furnace faces east
        helper.setBlock(first, ModBlocks.HOLLOW_STONE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FURNACE));
        helper.useBlock(first, player, hitOn(helper, first, Direction.EAST));
        com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, first);
        if (be == null || be.getInnerState() != east) {
            helper.fail("the Hollowstone holds " + (be == null ? null : be.getInnerState()) + ", expected " + east, first); return;
        }

        // saved, and loaded into another Hollowstone
        net.minecraft.nbt.CompoundTag saved = be.saveWithoutMetadata();
        if (!"minecraft:furnace".equals(saved.getString("InnerBlock")) || !saved.contains("InnerState", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            helper.fail("saved as " + saved, first); return;
        }
        helper.setBlock(loaded, filledShell);
        com.ideomancer.ideomod.block.HollowstoneBlockEntity other = hollowstoneAt(helper, loaded);
        if (other == null) { helper.fail("no Hollowstone block entity", loaded); return; }
        other.load(saved);
        if (other.getInnerState() != east) {
            helper.fail("loaded from the save, the Hollowstone holds " + other.getInnerState(), loaded); return;
        }
        // the tag sent to clients
        other.load(new net.minecraft.nbt.CompoundTag());
        if (other.hasInnerBlock()) { helper.fail("an empty tag did not empty the Hollowstone", loaded); return; }
        other.load(be.getUpdateTag());
        if (other.getInnerState() != east) {
            helper.fail("loaded from the client update tag, the Hollowstone holds " + other.getInnerState(), loaded); return;
        }

        // pick-block
        ItemStack picked = ModBlocks.HOLLOW_STONE.get().getCloneItemStack(level, helper.absolutePos(first), helper.getBlockState(first));
        if (com.ideomancer.ideomod.block.HollowstoneBlockEntity.getInnerStateFromStack(picked) != Blocks.FURNACE.defaultBlockState()
                || picked.getTagElement("BlockEntityTag").contains("InnerState")) {
            helper.fail("the pick-block item carries " + picked.getTagElement("BlockEntityTag"), first); return;
        }

        // Silk Touch drop, placed again by a player looking another way
        ItemStack silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, 1);
        List<ItemStack> drops = Block.getDrops(helper.getBlockState(first), level, helper.absolutePos(first), be, null, silk);
        if (drops.size() != 1 || !drops.get(0).is(ModItems.HOLLOW_STONE.get())) {
            helper.fail("Silk Touch dropped " + drops, first); return;
        }
        ItemStack drop = drops.get(0);
        if (com.ideomancer.ideomod.block.HollowstoneBlockEntity.getInnerStateFromStack(drop) != Blocks.FURNACE.defaultBlockState()
                || drop.getTagElement("BlockEntityTag").contains("InnerState")) {
            helper.fail("the Silk Touch drop carries " + drop.getTagElement("BlockEntityTag"), first); return;
        }
        // it stacks with the drop and the pick-block item of a Hollowstone whose furnace faces another way
        other.setInnerState(Blocks.FURNACE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        List<ItemStack> otherDrops = Block.getDrops(helper.getBlockState(loaded), level, helper.absolutePos(loaded), other, null, silk);
        ItemStack otherPicked = ModBlocks.HOLLOW_STONE.get().getCloneItemStack(level, helper.absolutePos(loaded), helper.getBlockState(loaded));
        if (otherDrops.size() != 1 || !ItemStack.isSameItemSameTags(drop, otherDrops.get(0))
                || !ItemStack.isSameItemSameTags(drop, otherPicked) || !ItemStack.isSameItemSameTags(drop, picked)) {
            helper.fail("filled Hollowstone items holding a furnace do not stack: " + drop.getTag() + ", "
                    + otherDrops + ", " + otherPicked.getTag() + ", " + picked.getTag(), loaded); return;
        }
        BlockState south = Blocks.FURNACE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        look(player, 180f, 0f);   // looking north: the furnace faces south
        player.setItemInHand(InteractionHand.MAIN_HAND, drop.copy());
        BlockPos target = helper.absolutePos(placeAt);
        ((net.minecraft.world.item.BlockItem) drop.getItem()).place(new net.minecraft.world.item.context.BlockPlaceContext(
                player, InteractionHand.MAIN_HAND, player.getMainHandItem(),
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(target), Direction.UP, target, false)));
        com.ideomancer.ideomod.block.HollowstoneBlockEntity placed = hollowstoneAt(helper, placeAt);
        if (placed == null || !helper.getBlockState(placeAt).getValue(HollowstoneBlock.FILLED) || placed.getInnerState() != south) {
            helper.fail("placing the drop gave " + helper.getBlockState(placeAt) + " holding "
                    + (placed == null ? null : placed.getInnerState()), placeAt); return;
        }
        helper.succeed();
    }

    /**
     * A filled Hollowstone item placed by a player: the block inside is turned by its own placement
     * rules for this placement, whatever state the item carries. A furnace faces the player, a
     * log lies along the axis of the clicked face. The item here is the last one in a survival
     * player's hand, so the hand is empty by the time the block is down.
     */
    @GameTest(template = EMPTY)
    public static void filledHollowstoneItemPlacedByAPlayerFollowsTheInnerBlocksFacingRules(GameTestHelper helper) {
        Player player = mockPlayer(helper, false);
        var horizontal = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        var axis = net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
        BlockState furnaceEast = Blocks.FURNACE.defaultBlockState().setValue(horizontal, Direction.EAST);
        BlockState logX = Blocks.OAK_LOG.defaultBlockState().setValue(axis, Direction.Axis.X);

        // {state the item carries, yaw, clicked face} -> the state expected inside
        Object[][] cases = {
                {furnaceEast, 180f, Direction.UP, Blocks.FURNACE.defaultBlockState().setValue(horizontal, Direction.SOUTH)},   // looking north
                {furnaceEast, 270f, Direction.UP, Blocks.FURNACE.defaultBlockState().setValue(horizontal, Direction.WEST)},    // looking east
                {Blocks.FURNACE.defaultBlockState(), 90f, Direction.UP, furnaceEast},                                          // looking west
                {logX, 0f, Direction.UP, Blocks.OAK_LOG.defaultBlockState().setValue(axis, Direction.Axis.Y)},
                {logX, 0f, Direction.NORTH, Blocks.OAK_LOG.defaultBlockState().setValue(axis, Direction.Axis.Z)},
                {Blocks.OAK_LOG.defaultBlockState(), 0f, Direction.EAST, logX},
        };
        for (int i = 0; i < cases.length; i++) {
            BlockPos pos = new BlockPos(i % 3 * 2, 1 + i / 3 * 2, 1);
            ItemStack item = new ItemStack(ModItems.HOLLOW_STONE.get());
            com.ideomancer.ideomod.block.HollowstoneBlockEntity.setInnerStateOnStack(item, (BlockState) cases[i][0]);
            look(player, (Float) cases[i][1], 0f);
            player.setItemInHand(InteractionHand.MAIN_HAND, item);
            var result = ((net.minecraft.world.item.BlockItem) item.getItem()).place(new net.minecraft.world.item.context.BlockPlaceContext(
                    player, InteractionHand.MAIN_HAND, item, hitOn(helper, pos, (Direction) cases[i][2])));

            com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
            BlockState inner = be == null ? null : be.getInnerState();
            if (!result.consumesAction() || be == null || !helper.getBlockState(pos).getValue(HollowstoneBlock.FILLED) || inner != cases[i][3]) {
                helper.fail("case " + i + " (item carrying " + cases[i][0] + ", yaw " + cases[i][1] + ", clicked " + cases[i][2]
                        + "): " + result + ", the Hollowstone holds " + inner + ", expected " + cases[i][3], pos);
                return;
            }
            if (!item.isEmpty()) { helper.fail("case " + i + ": the placed item was not used up", pos); return; }
        }
        helper.succeed();
    }

    /**
     * Without a player there is nobody to turn the inner block to, so the state the item carries
     * is the one that ends up inside: placed the way the Placer and dispensers place (no player in
     * the placement), and when the item's data is loaded into a block that was simply set.
     */
    @GameTest(template = EMPTY)
    public static void filledHollowstoneItemPlacedWithoutAPlayerKeepsItsStoredState(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockState furnaceEast = Blocks.FURNACE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        BlockState logX = Blocks.OAK_LOG.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X);
        BlockState[] stored = {furnaceEast, logX};

        for (int i = 0; i < stored.length; i++) {
            // placed by a machine: facing south, as a Placer pointing south would
            BlockPos machinePlaced = new BlockPos(1 + i * 2, 1, 1);
            ItemStack item = new ItemStack(ModItems.HOLLOW_STONE.get());
            com.ideomancer.ideomod.block.HollowstoneBlockEntity.setInnerStateOnStack(item, stored[i]);
            var result = ((net.minecraft.world.item.BlockItem) item.getItem()).place(new net.minecraft.world.item.context.DirectionalPlaceContext(
                    level, helper.absolutePos(machinePlaced), Direction.SOUTH, item, Direction.SOUTH));
            com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, machinePlaced);
            if (!result.consumesAction() || be == null || be.getInnerState() != stored[i]) {
                helper.fail("placed without a player (" + result + "), the Hollowstone holds "
                        + (be == null ? null : be.getInnerState()) + ", expected " + stored[i], machinePlaced);
                return;
            }

            // the block set, then the item's data loaded into it
            BlockPos set = new BlockPos(1 + i * 2, 1, 3);
            ItemStack carried = new ItemStack(ModItems.HOLLOW_STONE.get());
            com.ideomancer.ideomod.block.HollowstoneBlockEntity.setInnerStateOnStack(carried, stored[i]);
            helper.setBlock(set, ModBlocks.HOLLOW_STONE.get().defaultBlockState().setValue(HollowstoneBlock.FILLED, true));
            com.ideomancer.ideomod.block.HollowstoneBlockEntity setBe = hollowstoneAt(helper, set);
            if (setBe == null) { helper.fail("no Hollowstone block entity", set); return; }
            setBe.load(carried.getTagElement("BlockEntityTag").copy());
            if (setBe.getInnerState() != stored[i]) {
                helper.fail("loaded from the item's data, the Hollowstone holds " + setBe.getInnerState() + ", expected " + stored[i], set);
                return;
            }
        }
        helper.succeed();
    }

    /**
     * A Hollowstone saved before 2026-11-26 has only the inner block's id (InnerBlock). It loads
     * as that block's default state, on a block and on an item, and a default state is still
     * saved that way. A state tag that names another block than InnerBlock is not used; one whose
     * block no longer exists is kept as it is; a malformed one is read as nothing.
     */
    @GameTest(template = EMPTY)
    public static void oldHollowstoneSaveLoadsAsTheDefaultState(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.HOLLOW_STONE.get().defaultBlockState().setValue(HollowstoneBlock.FILLED, true));
        com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
        if (be == null) { helper.fail("no Hollowstone block entity", pos); return; }

        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        old.putString("InnerBlock", "minecraft:furnace");
        be.load(old.copy());
        if (be.getInnerState() != Blocks.FURNACE.defaultBlockState() || be.getInnerBlock() != Blocks.FURNACE) {
            helper.fail("an old save loaded as " + be.getInnerState(), pos); return;
        }
        net.minecraft.nbt.CompoundTag again = be.saveWithoutMetadata();
        if (!again.equals(old)) { helper.fail("a default state was saved as " + again + ", not " + old, pos); return; }

        ItemStack oldItem = new ItemStack(ModItems.HOLLOW_STONE.get());
        oldItem.getOrCreateTag().put("BlockEntityTag", old.copy());
        if (com.ideomancer.ideomod.block.HollowstoneBlockEntity.getInnerStateFromStack(oldItem) != Blocks.FURNACE.defaultBlockState()) {
            helper.fail("an old item reads as " + com.ideomancer.ideomod.block.HollowstoneBlockEntity.getInnerStateFromStack(oldItem), pos); return;
        }

        // a state tag for another block than InnerBlock names: InnerBlock decides
        net.minecraft.nbt.CompoundTag mixed = old.copy();
        mixed.put("InnerState", net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.OAK_LOG.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X)));
        be.load(mixed);
        if (be.getInnerState() != Blocks.FURNACE.defaultBlockState()) {
            helper.fail("a state tag naming another block was used: " + be.getInnerState(), pos); return;
        }

        // a block that no longer exists: nothing to show, but its id and state stay in the save
        net.minecraft.nbt.CompoundTag gone = new net.minecraft.nbt.CompoundTag();
        gone.putString("InnerBlock", "nomod:gone");
        net.minecraft.nbt.CompoundTag goneState = new net.minecraft.nbt.CompoundTag();
        goneState.putString("Name", "nomod:gone");
        net.minecraft.nbt.CompoundTag goneProps = new net.minecraft.nbt.CompoundTag();
        goneProps.putString("facing", "east");
        goneState.put("Properties", goneProps);
        gone.put("InnerState", goneState);
        be.load(gone.copy());
        if (be.getInnerState() != null || !be.hasInnerBlock() || !be.saveWithoutMetadata().equals(gone)) {
            helper.fail("a missing block loaded as " + be.getInnerState() + " and saved as " + be.saveWithoutMetadata(), pos); return;
        }

        // malformed ids: read as nothing, without throwing
        try {
            net.minecraft.nbt.CompoundTag bad = new net.minecraft.nbt.CompoundTag();
            net.minecraft.nbt.CompoundTag badState = new net.minecraft.nbt.CompoundTag();
            badState.putString("Name", "Bad Id");
            bad.put("InnerState", badState);
            be.load(bad.copy());
            if (be.getInnerState() != null || be.hasInnerBlock()) { helper.fail("a malformed state tag was read as " + be.getInnerState(), pos); return; }
            bad.putString("InnerBlock", "Bad Id");
            be.load(bad);
            if (be.getInnerState() != null || be.hasInnerBlock()) { helper.fail("a malformed id was read as " + be.getInnerState(), pos); return; }
        } catch (RuntimeException e) {
            helper.fail("a malformed inner state threw: " + e); return;
        }
        helper.succeed();
    }

    // ==================== Hollowstone moved by pistons (2026-11-26) ====================

    /** A filled Hollowstone at a test position, holding the given state. */
    private static void placeFilledHollowstone(GameTestHelper helper, BlockPos pos, BlockState inner) {
        helper.setBlock(pos, ModBlocks.HOLLOW_STONE.get().defaultBlockState().setValue(HollowstoneBlock.FILLED, true));
        com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
        if (be != null) be.setInnerState(inner);
    }

    /** Null if a filled Hollowstone holding exactly {@code inner} stands at the position, else what is wrong. */
    private static String filledHollowstoneProblem(GameTestHelper helper, BlockPos pos, BlockState inner) {
        BlockState state = helper.getBlockState(pos);
        if (!state.is(ModBlocks.HOLLOW_STONE.get())) return "there is no Hollowstone there but " + state.getBlock();
        if (!state.getValue(HollowstoneBlock.FILLED)) return "the Hollowstone there is not filled";
        com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
        if (be == null) return "the Hollowstone there has no block entity";
        return be.getInnerState() == inner ? null : "the Hollowstone there holds " + be.getInnerState() + ", not " + inner;
    }

    /**
     * A piston pushes a filled Hollowstone (until 2026-11-26 it could not be moved), and it arrives
     * with the same inner block in the same state: a log lying along X, and a furnace facing east
     * (a block that would not move standing in the world; inside it is only held and shown).
     */
    @GameTest(template = EMPTY)
    public static void pistonPushesFilledHollowstoneWithItsInnerState(GameTestHelper helper) {
        BlockState[] inner = {
                Blocks.OAK_LOG.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X),
                Blocks.FURNACE.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)};
        for (int i = 0; i < inner.length; i++) {
            int z = 1 + i * 2;
            placeFilledHollowstone(helper, new BlockPos(2, 2, z), inner[i]);
            helper.setBlock(new BlockPos(1, 2, z), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
            helper.setBlock(new BlockPos(0, 2, z), Blocks.REDSTONE_BLOCK);
        }
        helper.runAfterDelay(10, () -> {
            for (int i = 0; i < inner.length; i++) {
                BlockPos to = new BlockPos(3, 2, 1 + i * 2);
                String problem = filledHollowstoneProblem(helper, to, inner[i]);
                if (problem != null) { helper.fail("after the push: " + problem, to); return; }
                if (helper.getBlockState(to.west()).is(ModBlocks.HOLLOW_STONE.get())) { helper.fail("the Hollowstone is also still where it was", to.west()); return; }
            }
            helper.succeed();
        });
    }

    /** A sticky piston pushes a filled Hollowstone out and pulls it back: it is back where it was, inner state intact. */
    @GameTest(template = EMPTY)
    public static void stickyPistonPullsFilledHollowstoneWithItsInnerState(GameTestHelper helper) {
        BlockPos home = new BlockPos(2, 2, 3), out = new BlockPos(3, 2, 3);
        BlockState log = Blocks.OAK_LOG.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Z);
        placeFilledHollowstone(helper, home, log);
        helper.setBlock(new BlockPos(1, 2, 3), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(new BlockPos(0, 2, 3), Blocks.REDSTONE_BLOCK);
        boolean[] wentOut = {false};
        helper.runAfterDelay(8, () -> {
            wentOut[0] = filledHollowstoneProblem(helper, out, log) == null;
            helper.setBlock(new BlockPos(0, 2, 3), Blocks.AIR);
        });
        helper.runAfterDelay(18, () -> {
            if (!wentOut[0]) { helper.fail("the sticky piston did not push the Hollowstone out with its inner block", out); return; }
            String problem = filledHollowstoneProblem(helper, home, log);
            if (problem != null) { helper.fail("after the pull: " + problem, home); return; }
            if (!helper.getBlockState(out).isAir()) { helper.fail("after the pull there is still " + helper.getBlockState(out).getBlock() + " out there", out); return; }
            helper.succeed();
        });
    }

    /**
     * A Hollowstone holding a block that a frame cannot move either (obsidian) is not moved, the
     * same rule as for framed blocks; it and its inner block stay as they were.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneHoldingObsidianIsNotMovedByAPiston(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 1);
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        placeFilledHollowstone(helper, pos, obsidian);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(new BlockPos(0, 2, 1), Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(10, () -> {
            String problem = filledHollowstoneProblem(helper, pos, obsidian);
            if (problem != null) { helper.fail("after the push: " + problem, pos); return; }
            if (!helper.getBlockState(pos.east()).isAir()) { helper.fail("the piston moved it: beyond is " + helper.getBlockState(pos.east()).getBlock(), pos.east()); return; }
            helper.succeed();
        });
    }

    /**
     * A filled Hollowstone destroyed while a piston moves it loses nothing: its inner block drops
     * as an item beside what the Hollowstone itself drops, once, and nothing is left waiting to
     * land in whatever is put there next.
     */
    private static void destroyedMovingHollowstoneDropsItsInnerBlock(GameTestHelper helper, java.util.function.Consumer<BlockPos> destroy,
                                                                     boolean shardsToo) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        boolean[] hit = {false};
        for (int y = 0; y <= 4; y++) helper.setBlock(2, y, 3, Blocks.AIR);
        placeFilledHollowstone(helper, from, Blocks.OAK_LOG.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X));
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        helper.onEachTick(() -> {
            BlockPos abs = helper.absolutePos(to);
            if (hit[0] || !(level.getBlockEntity(abs) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity)) return;
            hit[0] = true;
            destroy.accept(abs);
        });
        helper.runAfterDelay(16, () -> {
            if (!hit[0]) { helper.fail("never caught the Hollowstone mid-move", to); return; }
            List<String> drops = dropsNear(helper, to, true);
            if (!drops.contains("minecraft:oak_log x1")) { helper.fail("destroyed mid-move it dropped " + drops + ", expected its oak log once", to); return; }
            if (shardsToo && drops.stream().noneMatch(line -> line.startsWith("ideomod:hollow_stone_shard x"))) {
                helper.fail("destroyed mid-move it dropped " + drops + ", expected its shards too", to); return;
            }
            if (com.ideomancer.ideomod.block.movement.MovingBlockEntityData.hasPending(level.dimension().location().toString(), helper.absolutePos(to))) {
                helper.fail("the destroyed block's move data is still waiting", to); return;
            }
            if (!helper.getBlockState(to).isAir()) { helper.fail("the destroyed block is back: " + helper.getBlockState(to).getBlock(), to); return; }
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void destroyedMovingHollowstoneDropsItsInnerBlock(GameTestHelper helper) {
        destroyedMovingHollowstoneDropsItsInnerBlock(helper, abs -> helper.getLevel().destroyBlock(abs, true), true);
    }

    /** The same blown up. (An explosion may take some or all of the shards, as it does standing still.) */
    @GameTest(template = EMPTY)
    public static void explodedMovingHollowstoneDropsItsInnerBlock(GameTestHelper helper) {
        destroyedMovingHollowstoneDropsItsInnerBlock(helper, abs -> explodeAt(helper, abs), false);
    }

    /**
     * An item with data of its own (a shulker box with something in it, a named furnace) is
     * refused: the block inside Hollowstone could not keep that data. The Hollowstone stays
     * empty and the item stays in the hand exactly as it was. The same items without the data go in.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneRefusesItemsCarryingData(GameTestHelper helper) {
        Player player = mockPlayer(helper, false);

        ItemStack fullBox = new ItemStack(Items.SHULKER_BOX);
        net.minecraft.core.NonNullList<ItemStack> inBox = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        inBox.set(0, new ItemStack(Items.DIAMOND, 5));
        fullBox.getOrCreateTag().put("BlockEntityTag",
                net.minecraft.world.ContainerHelper.saveAllItems(new net.minecraft.nbt.CompoundTag(), inBox));
        ItemStack namedFurnace = new ItemStack(Items.FURNACE);
        namedFurnace.setHoverName(net.minecraft.network.chat.Component.literal("Smelter"));
        ItemStack[] refused = {fullBox, namedFurnace};
        ItemStack[] taken = {new ItemStack(Items.SHULKER_BOX), new ItemStack(Items.FURNACE)};

        for (int i = 0; i < refused.length; i++) {
            BlockPos pos = new BlockPos(1 + i * 2, 1, 1);
            helper.setBlock(pos, ModBlocks.HOLLOW_STONE.get());
            ItemStack before = refused[i].copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, refused[i]);
            net.minecraft.world.InteractionResult result = useItemOnBlock(helper, pos, player, Direction.UP);
            if (result != net.minecraft.world.InteractionResult.PASS
                    || helper.getBlockState(pos).getValue(HollowstoneBlock.FILLED)
                    || hollowstoneAt(helper, pos) == null || hollowstoneAt(helper, pos).hasInnerBlock()) {
                helper.fail("Hollowstone took " + before + " (" + result + ")", pos); return;
            }
            if (!ItemStack.matches(player.getMainHandItem(), before)) {
                helper.fail("the refused item changed: " + player.getMainHandItem() + ", was " + before, pos); return;
            }

            // the same item without the data goes in
            Item plain = taken[i].getItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, taken[i]);
            result = useItemOnBlock(helper, pos, player, Direction.UP);
            com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
            if (!result.consumesAction() || !helper.getBlockState(pos).getValue(HollowstoneBlock.FILLED)
                    || be == null || be.getInnerBlock() != ((net.minecraft.world.item.BlockItem) plain).getBlock()
                    || !player.getMainHandItem().isEmpty()) {
                helper.fail("Hollowstone did not take a plain " + plain + " (" + result + ")", pos); return;
            }
        }
        helper.succeed();
    }

    /**
     * What is not a full cube still stays out of Hollowstone, with or without a block entity: a
     * slab, stairs, a chest, cobweb (full outline, but walked through). So do Hollowstone itself
     * and a framed block. Soul sand, mud and honey (full to look at, a little short to stand on)
     * and glass go in.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneStillRefusesWhatIsNotAFullCube(GameTestHelper helper) {
        Player player = mockPlayer(helper, false);
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.HOLLOW_STONE.get());

        Item[] refused = {Items.STONE_SLAB, Items.OAK_STAIRS, Items.CHEST, Items.COBWEB, Items.HOPPER, Items.OAK_FENCE,
                ModItems.HOLLOW_STONE.get(), ModBlocks.IRON_FRAMED_BLOCK.get().asItem(), Items.DIAMOND};
        for (Item item : refused) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 3));
            net.minecraft.world.InteractionResult result = useItemOnBlock(helper, pos, player, Direction.UP);
            if (result != net.minecraft.world.InteractionResult.PASS
                    || helper.getBlockState(pos).getValue(HollowstoneBlock.FILLED) || player.getMainHandItem().getCount() != 3) {
                helper.fail("Hollowstone took " + item + " (" + result + ")", pos); return;
            }
        }

        Item[] taken = {Items.SOUL_SAND, Items.MUD, Items.HONEY_BLOCK, Items.GLASS};
        for (Item item : taken) {
            helper.setBlock(pos, Blocks.AIR);
            helper.setBlock(pos, ModBlocks.HOLLOW_STONE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 3));
            net.minecraft.world.InteractionResult result = useItemOnBlock(helper, pos, player, Direction.UP);
            com.ideomancer.ideomod.block.HollowstoneBlockEntity be = hollowstoneAt(helper, pos);
            if (!result.consumesAction() || be == null || be.getInnerBlock() != ((net.minecraft.world.item.BlockItem) item).getBlock()
                    || player.getMainHandItem().getCount() != 2) {
                helper.fail("Hollowstone refused " + item + " (" + result + ")", pos); return;
            }
        }
        helper.succeed();
    }

    /**
     * The dark inside of a Hollowstone's shell, drawn behind a see-through inner block. The look
     * itself cannot be tested here; this checks the geometry the renderer draws: each inside
     * face lies just within its side of the block, covers that side, and is wound so that it
     * faces INTO the block (vanilla's own cube faces are wound so that (c1 - c0) x (c2 - c0)
     * points out of the block, and the game draws a face only from the side that points to).
     * And that the faces are asked for behind glass, ice, slime and leaves, not behind stone.
     */
    @GameTest(template = EMPTY)
    public static void hollowstoneInsideFacesLieWithinTheShellAndFaceInward(GameTestHelper helper) {
        float inset = com.ideomancer.ideomod.client.render.HollowstoneInsideFaces.INSET;
        if (!(inset > 0f && inset < 0.001f)) { helper.fail("inset " + inset + " is not between the shell (0) and the inner block (0.001)"); return; }

        for (Direction side : Direction.values()) {
            var corners = com.ideomancer.ideomod.client.render.HollowstoneInsideFaces.corners(side);
            if (corners.length != 4) { helper.fail(side + ": " + corners.length + " corners"); return; }
            float[][] p = new float[4][];
            java.util.Set<String> places = new java.util.HashSet<>(), uvs = new java.util.HashSet<>();
            for (int i = 0; i < 4; i++) {
                p[i] = new float[]{corners[i].x(), corners[i].y(), corners[i].z()};
                for (Direction.Axis a : Direction.Axis.values()) {
                    float value = p[i][a.ordinal()];
                    boolean low = Math.abs(value - inset) < 1e-6f, high = Math.abs(value - (1f - inset)) < 1e-6f;
                    if (!low && !high) { helper.fail(side + " corner " + i + ": " + a + " = " + value); return; }
                    // on this side's own axis every corner is on this side
                    if (a == side.getAxis() && high != (side.getAxisDirection() == Direction.AxisDirection.POSITIVE)) {
                        helper.fail(side + " corner " + i + " is on the wrong side of the block: " + a + " = " + value); return;
                    }
                }
                places.add(Math.round(p[i][0]) + "," + Math.round(p[i][1]) + "," + Math.round(p[i][2]));
                if ((corners[i].u() != 0f && corners[i].u() != 1f) || (corners[i].v() != 0f && corners[i].v() != 1f)) {
                    helper.fail(side + " corner " + i + ": texture " + corners[i].u() + "," + corners[i].v()); return;
                }
                uvs.add(corners[i].u() + "," + corners[i].v());
            }
            if (places.size() != 4 || uvs.size() != 4) {
                helper.fail(side + ": the corners do not cover the side (" + places + ") or the texture (" + uvs + ")"); return;
            }
            // winding: both triangles of the quad face into the block
            for (int[] tri : new int[][]{{0, 1, 2}, {0, 2, 3}}) {
                float ax = p[tri[1]][0] - p[tri[0]][0], ay = p[tri[1]][1] - p[tri[0]][1], az = p[tri[1]][2] - p[tri[0]][2];
                float bx = p[tri[2]][0] - p[tri[0]][0], by = p[tri[2]][1] - p[tri[0]][1], bz = p[tri[2]][2] - p[tri[0]][2];
                float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
                float outward = nx * side.getStepX() + ny * side.getStepY() + nz * side.getStepZ();
                if (!(outward < -0.9f)) {
                    helper.fail(side + ": the inside face does not face into the block (normal " + nx + "," + ny + "," + nz + ")"); return;
                }
            }
            // texture the right way up on the four walls: the top of the texture at the top of the block
            if (side.getAxis().isHorizontal()) {
                for (int i = 0; i < 4; i++) {
                    if ((corners[i].v() == 0f) != (corners[i].y() > 0.5f)) { helper.fail(side + ": the texture is not upright"); return; }
                }
            }
        }

        Block[] seeThrough = {Blocks.GLASS, Blocks.RED_STAINED_GLASS, Blocks.ICE, Blocks.SLIME_BLOCK, Blocks.OAK_LEAVES, Blocks.HONEY_BLOCK};
        Block[] solid = {Blocks.STONE, Blocks.FURNACE, Blocks.OAK_LOG, Blocks.GLOWSTONE, Blocks.SOUL_SAND};
        for (Block b : seeThrough) {
            if (!com.ideomancer.ideomod.client.render.HollowstoneInsideFaces.wantedFor(b.defaultBlockState())) {
                helper.fail("no dark inside behind " + b); return;
            }
        }
        for (Block b : solid) {
            if (com.ideomancer.ideomod.client.render.HollowstoneInsideFaces.wantedFor(b.defaultBlockState())) {
                helper.fail("a dark inside is drawn behind " + b + ", which hides it"); return;
            }
        }
        helper.succeed();
    }

    /** The Hollowstone block entity at a test position, or null if there is none (or another kind). */
    private static com.ideomancer.ideomod.block.HollowstoneBlockEntity hollowstoneAt(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof com.ideomancer.ideomod.block.HollowstoneBlockEntity be ? be : null;
    }

    /** A click on the given face of the block at a test position. */
    private static net.minecraft.world.phys.BlockHitResult hitOn(GameTestHelper helper, BlockPos pos, Direction face) {
        BlockPos abs = helper.absolutePos(pos);
        return new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(abs).relative(face, 0.5), face, abs, false);
    }

    /**
     * The block's own answer to being used with the item in the player's main hand, without the
     * item's own use after a refusal (GameTestHelper.useBlock goes on to that, which would place
     * a refused block beside the clicked one).
     */
    private static net.minecraft.world.InteractionResult useItemOnBlock(GameTestHelper helper, BlockPos pos, Player player, Direction face) {
        return helper.getBlockState(pos).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hitOn(helper, pos, face));
    }

    /**
     * A stand-in player in survival or creative. helper.makeMockPlayer() is always creative on
     * this version, and a creative player's hand is not used up.
     */
    private static Player mockPlayer(GameTestHelper helper, boolean creative) {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0.0f,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "test-mock-player")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return creative; }
        };
    }

    /** Turns a test player: yaw 0 looks south, 90 west, 180 north; pitch 90 looks straight down. */
    private static void look(Player player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setXRot(pitch);
    }

    // ==================== Items that carry contents: no nesting (2026-11-26) ====================

    /** A Machine Pipe's item as a broken pipe drops it: the block's item carrying the hopper from its slot. */
    private static ItemStack loadedMachineItem(GameTestHelper helper) {
        return com.ideomancer.ideomod.block.machine.MachineSwapHelper.createPreloadedStack(ModBlocks.MACHINE_PIPE.get());
    }

    /** The item in the slot of the machine a machine block's item would place, or an empty stack. */
    private static ItemStack slotItemCarriedBy(GameTestHelper helper, ItemStack machineItem) {
        net.minecraft.nbt.CompoundTag data = machineItem.getTagElement("BlockEntityTag");
        net.minecraft.core.NonNullList<ItemStack> slot = net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY);
        if (data != null) net.minecraft.world.ContainerHelper.loadAllItems(data, slot);
        return slot.get(0);
    }

    /**
     * A nested item as an old world may hold it (the machine slot no longer lets one be made): a
     * Machine Base's item carrying, in its slot, a Machine Pipe's item that carries its hopper.
     */
    private static ItemStack nestedMachineItem(GameTestHelper helper) {
        ItemStack outer = new ItemStack(ModItems.MACHINE_BLOCK.get());
        net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
        net.minecraft.world.ContainerHelper.saveAllItems(data, net.minecraft.core.NonNullList.withSize(1, loadedMachineItem(helper)));
        outer.getOrCreateTag().put("BlockEntityTag", data);
        return outer;
    }

    /**
     * How many of the stack a fresh bundle takes when the stack is right-clicked onto it (the
     * stack given is not changed).
     */
    private static int bundleTakes(GameTestHelper helper, ItemStack stack) {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        ItemStack offered = stack.copy();
        net.minecraft.world.inventory.Slot slot = new net.minecraft.world.inventory.Slot(new net.minecraft.world.SimpleContainer(1), 0, 0, 0);
        bundle.getItem().overrideOtherStackedOnMe(bundle, offered, slot, net.minecraft.world.inventory.ClickAction.SECONDARY,
                helper.makeMockPlayer(), net.minecraft.world.entity.SlotAccess.NULL);
        return stack.getCount() - offered.getCount();
    }

    /**
     * The machine slot takes nothing that holds items or can: not a machine block's item that
     * carries an item (the nesting that had no end), not a nested one, not a shulker box, not a
     * filled bundle. Not through the block's own checks, not from a hopper, not through an item
     * handler, not in the GUI. A refused item stays where it was. A machine block's item that
     * carries nothing goes in.
     *
     * An ordinary machine item (a pipe carrying its hopper) still fits in shulker boxes and
     * bundles; a nested one does not.
     */
    @GameTest(template = EMPTY)
    public static void machineSlotRefusesItemsCarryingContents(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2), boxPos = new BlockPos(4, 1, 2);
        BlockPos abs = helper.absolutePos(pos);
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        helper.setBlock(boxPos, Blocks.SHULKER_BOX);
        MachineFrameBlockEntity be = (MachineFrameBlockEntity) helper.getBlockEntity(pos);
        net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity box =
                (net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity) helper.getBlockEntity(boxPos);
        ItemStack loaded = loadedMachineItem(helper);
        ItemStack nested = nestedMachineItem(helper);
        ItemStack plain = new ItemStack(ModItems.MACHINE_BLOCK.get());
        ItemStack filledBundle = new ItemStack(Items.BUNDLE);
        net.minecraft.nbt.ListTag inBundle = new net.minecraft.nbt.ListTag();
        inBundle.add(new ItemStack(Items.STICK).save(new net.minecraft.nbt.CompoundTag()));
        filledBundle.getOrCreateTag().put("Items", inBundle);
        net.minecraft.world.inventory.Slot boxSlot = new net.minecraft.world.inventory.ShulkerBoxSlot(box, 0, 0, 0);

        for (ItemStack fits : new ItemStack[] {plain, loaded}) {
            String what = fits == plain ? "a machine block's item carrying nothing" : "a pipe's item carrying its hopper";
            if (!com.ideomancer.ideomod.util.ContainerNesting.fitsInsideContainerItems(fits)) { helper.fail(what + " says it does not fit inside container items"); return; }
            if (!box.canPlaceItemThroughFace(0, fits, Direction.UP) || !boxSlot.mayPlace(fits)) { helper.fail("a shulker box refuses " + what, boxPos); return; }
            if (bundleTakes(helper, fits) != 1) { helper.fail("a bundle refuses " + what); return; }
        }
        if (com.ideomancer.ideomod.util.ContainerNesting.fitsInsideContainerItems(nested)) { helper.fail("a nested item (carrying " + slotItemCarriedBy(helper, nested) + ") says it fits inside container items"); return; }
        // This version's game asks only the kind of item whether it fits; our mixins add the question for the stack.
        if (box.canPlaceItemThroughFace(0, nested, Direction.UP) || boxSlot.mayPlace(nested)) { helper.fail("a shulker box takes a nested item", boxPos); return; }
        if (!ItemStack.matches(net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, box, nested.copy(), Direction.UP), nested) || !box.isEmpty()) {
            helper.fail("a hopper put a nested item into a shulker box", boxPos); return;
        }
        if (bundleTakes(helper, nested) != 0) { helper.fail("a bundle takes a nested item"); return; }
        // a bundle right-clicked onto a slot holding a nested item leaves it in the slot
        net.minecraft.world.SimpleContainer shelf = new net.minecraft.world.SimpleContainer(1);
        shelf.setItem(0, nested.copy());
        ItemStack emptyBundle = new ItemStack(Items.BUNDLE);
        emptyBundle.getItem().overrideStackedOnOther(emptyBundle, new net.minecraft.world.inventory.Slot(shelf, 0, 0, 0),
                net.minecraft.world.inventory.ClickAction.SECONDARY, helper.makeMockPlayer());
        if (!ItemStack.matches(shelf.getItem(0), nested) || emptyBundle.hasTag()) {
            helper.fail("a bundle clicked onto a nested item took it (slot now " + shelf.getItem(0) + ", bundle " + emptyBundle.getTag() + ")"); return;
        }

        // The Machine Base registers no item handler of its own; another mod reaching it wraps it as below.
        net.minecraftforge.items.IItemHandler handler = new net.minecraftforge.items.wrapper.SidedInvWrapper(be, Direction.UP);
        Player player = mockPlayer(helper, false);
        com.ideomancer.ideomod.block.machine.MachineFrameMenu menu =
                new com.ideomancer.ideomod.block.machine.MachineFrameMenu(1, player.getInventory(), abs);
        int specSlot = com.ideomancer.ideomod.block.machine.MachineFrameMenu.SPEC_SLOT_INDEX;
        int firstInventorySlot = com.ideomancer.ideomod.block.machine.MachineFrameMenu.PLAYER_INV_START;

        for (ItemStack refused : new ItemStack[] {loaded, nested, new ItemStack(Items.SHULKER_BOX), filledBundle}) {
            String what = refused == loaded ? "a pipe's item carrying its hopper" : refused == nested ? "a nested item" : refused == filledBundle ? "a filled bundle" : "a shulker box";
            if (be.canPlaceItem(0, refused) || be.canPlaceItemThroughFace(0, refused, Direction.UP)) { helper.fail("the machine slot says it takes " + what, pos); return; }
            ItemStack rest = handler.insertItem(0, refused.copy(), false);
            if (!ItemStack.matches(rest, refused) || !be.getItem(0).isEmpty()) { helper.fail("the item handler put " + what + " into the machine slot (left over: " + rest + ")", pos); return; }
            rest = net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, be, refused.copy(), Direction.UP);   // what a hopper does
            if (!ItemStack.matches(rest, refused) || !be.getItem(0).isEmpty()) { helper.fail("a hopper put " + what + " into the machine slot (left over: " + rest + ")", pos); return; }
            if (menu.getSlot(specSlot).mayPlace(refused)) { helper.fail("the GUI's machine slot takes " + what, pos); return; }
            player.getInventory().setItem(9, refused.copy());
            menu.quickMoveStack(player, firstInventorySlot);
            if (!ItemStack.matches(player.getInventory().getItem(9), refused) || !be.getItem(0).isEmpty()) {
                helper.fail("a shift-click moved " + what + " (inventory now " + player.getInventory().getItem(9) + ", slot " + be.getItem(0) + ")", pos); return;
            }
            player.getInventory().setItem(9, ItemStack.EMPTY);
        }

        if (!menu.getSlot(specSlot).mayPlace(plain)) { helper.fail("the GUI's machine slot refuses a machine block's item that carries nothing", pos); return; }
        ItemStack rest = net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, be, plain.copy(), Direction.UP);
        MachineFrameBlockEntity after = (MachineFrameBlockEntity) helper.getBlockEntity(pos);
        if (!rest.isEmpty() || !after.getItem(0).is(ModItems.MACHINE_BLOCK.get()) || !helper.getBlockState(pos).is(ModBlocks.MACHINE_BRACE.get())) {
            helper.fail("a machine block's item that carries nothing did not go in: left over " + rest + ", slot " + after.getItem(0) + ", block " + helper.getBlockState(pos).getBlock(), pos); return;
        }
        helper.succeed();
    }

    /**
     * A Machine Storage refuses a nested item (an old world's): its own checks, the item handler,
     * the GUI's slots, and a hopper standing on it (which keeps the item). An ordinary machine item
     * (a pipe carrying its hopper) goes in through the hopper, and a shulker box goes in too, as
     * into a chest: a Storage spills what it holds when broken, it is not an item that carries it.
     */
    @GameTest(template = EMPTY, timeoutTicks = 120)
    public static void storageRefusesNestedItemsOnly(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2), above = pos.above();
        var storage = placeStorage(helper, pos, 0);
        ItemStack loaded = loadedMachineItem(helper);
        ItemStack nested = nestedMachineItem(helper);
        helper.setBlock(above, Blocks.HOPPER);
        net.minecraft.world.level.block.entity.HopperBlockEntity hopper =
                (net.minecraft.world.level.block.entity.HopperBlockEntity) helper.getBlockEntity(above);
        hopper.setItem(0, nested.copy());

        int first = com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity.FIRST_SLOT;
        if (storage.canPlaceItem(first, nested) || storage.canPlaceItemThroughFace(first, nested, Direction.NORTH)) {
            helper.fail("the Storage says it takes a nested item", pos); return;
        }
        if (!storage.canPlaceItem(first, loaded) || !storage.canPlaceItemThroughFace(first, loaded, Direction.NORTH)) {
            helper.fail("the Storage says it refuses a pipe's item carrying its hopper", pos); return;
        }
        ItemStack rest = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(storage.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElse(null), nested.copy(), false);
        if (!ItemStack.matches(rest, nested)) { helper.fail("the Storage's item handler took a nested item (left over: " + rest + ")", pos); return; }
        Player player = mockPlayer(helper, false);
        com.ideomancer.ideomod.block.machine.MachineFrameMenu menu =
                new com.ideomancer.ideomod.block.machine.MachineFrameMenu(1, player.getInventory(), helper.absolutePos(pos));
        net.minecraft.world.inventory.Slot guiSlot = menu.getSlot(com.ideomancer.ideomod.block.machine.MachineFrameMenu.STORAGE_SLOT_START);
        if (guiSlot.mayPlace(nested)) { helper.fail("the GUI's Storage slots take a nested item", pos); return; }
        if (!guiSlot.mayPlace(loaded)) { helper.fail("the GUI's Storage slots refuse a pipe's item carrying its hopper", pos); return; }

        helper.runAfterDelay(30, () -> {
            for (int slot = first; slot < storage.getContainerSize(); slot++) {
                if (!storage.getItem(slot).isEmpty()) { helper.fail("the hopper put " + storage.getItem(slot) + " into the Storage", pos); return; }
            }
            if (!ItemStack.matches(hopper.getItem(0), nested)) { helper.fail("the refused item did not stay in the hopper: " + hopper.getItem(0), above); return; }
            hopper.setItem(0, loaded.copy());
        });
        helper.runAfterDelay(60, () -> {
            if (!ItemStack.matches(storage.getItem(first), loaded) || !hopper.getItem(0).isEmpty()) {
                helper.fail("a pipe's item carrying its hopper did not go from the hopper into the Storage (there: " + storage.getItem(first) + ")", pos); return;
            }
            ItemStack boxLeft = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(
                    storage.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElse(null), new ItemStack(Items.SHULKER_BOX), false);
            if (!boxLeft.isEmpty()) { helper.fail("the Storage refused a shulker box (a chest takes one)", pos); return; }
            helper.succeed();
        });
    }

    /**
     * A Machine Pipe refuses a nested item (an old world's): its own checks, its item handler, the
     * GUI's slot, and a hopper standing on it (which keeps the item). An ordinary machine item (a
     * pipe carrying its hopper) goes in.
     */
    @GameTest(template = EMPTY, timeoutTicks = 120)
    public static void pipeRefusesNestedItemsOnly(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2), above = pos.above();
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(pos)).setItem(0, new ItemStack(Items.HOPPER));
        com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity pipe = (com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(pos);
        ItemStack loaded = loadedMachineItem(helper);
        ItemStack nested = nestedMachineItem(helper);
        helper.setBlock(above, Blocks.HOPPER);
        net.minecraft.world.level.block.entity.HopperBlockEntity hopper =
                (net.minecraft.world.level.block.entity.HopperBlockEntity) helper.getBlockEntity(above);
        hopper.setItem(0, nested.copy());

        int transit = com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity.TRANSIT_SLOT;
        if (pipe.canPlaceItem(transit, nested) || pipe.canPlaceItemThroughFace(transit, nested, Direction.NORTH)) {
            helper.fail("the pipe says it takes a nested item", pos); return;
        }
        ItemStack rest = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(pipe.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElse(null), nested.copy(), false);
        if (!ItemStack.matches(rest, nested) || pipe.hasTransitItem()) { helper.fail("the pipe's item handler took a nested item (left over: " + rest + ")", pos); return; }
        Player player = mockPlayer(helper, false);
        com.ideomancer.ideomod.block.machine.MachineFrameMenu menu =
                new com.ideomancer.ideomod.block.machine.MachineFrameMenu(1, player.getInventory(), helper.absolutePos(pos));
        net.minecraft.world.inventory.Slot guiSlot = menu.getSlot(com.ideomancer.ideomod.block.machine.MachineFrameMenu.TRANSIT_SLOT_INDEX);
        if (guiSlot.mayPlace(nested)) { helper.fail("the GUI's pipe slot takes a nested item", pos); return; }
        if (!guiSlot.mayPlace(loaded)) { helper.fail("the GUI's pipe slot refuses a pipe's item carrying its hopper", pos); return; }

        helper.runAfterDelay(30, () -> {
            if (pipe.hasTransitItem()) { helper.fail("the hopper put " + pipe.getTransitItem() + " into the pipe", pos); return; }
            if (!ItemStack.matches(hopper.getItem(0), nested)) { helper.fail("the refused item did not stay in the hopper: " + hopper.getItem(0), above); return; }
            hopper.setItem(0, ItemStack.EMPTY);
            ItemStack left = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(pipe.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElse(null), loaded.copy(), false);
            if (!left.isEmpty() || !ItemStack.matches(pipe.getTransitItem(), loaded)) {
                helper.fail("the pipe refused a pipe's item carrying its hopper (in transit: " + pipe.getTransitItem() + ")", pos); return;
            }
            helper.succeed();
        });
    }

    /**
     * The Placer refuses a nested item (its own check, a hopper, an item handler, its GUI). An
     * ordinary machine item (a pipe carrying its hopper) goes in, and the Placer places it: a
     * Machine Pipe with its hopper in the slot.
     */
    @GameTest(template = EMPTY)
    public static void placerRefusesNestedItemsOnly(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2), target = pos.above();
        helper.setBlock(target, Blocks.AIR);
        helper.setBlock(pos, placerFacing(Direction.UP));
        com.ideomancer.ideomod.block.PlacerBlockEntity placer = (com.ideomancer.ideomod.block.PlacerBlockEntity) helper.getBlockEntity(pos);
        ItemStack loaded = loadedMachineItem(helper);
        ItemStack nested = nestedMachineItem(helper);
        if (placer.canPlaceItem(0, nested)) { helper.fail("the Placer says it takes a nested item", pos); return; }
        ItemStack rest = net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, placer, nested.copy(), Direction.UP);   // what a hopper does
        if (!ItemStack.matches(rest, nested) || !placer.isEmpty()) { helper.fail("a hopper put a nested item into the Placer", pos); return; }
        // The Placer registers no item handler of its own; another mod reaching it wraps it as below.
        net.minecraftforge.items.IItemHandler handler = new net.minecraftforge.items.wrapper.InvWrapper(placer);
        rest = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(handler, nested.copy(), false);
        if (!ItemStack.matches(rest, nested) || !placer.isEmpty()) { helper.fail("an item handler put a nested item into the Placer", pos); return; }
        Player player = mockPlayer(helper, false);
        net.minecraft.world.inventory.AbstractContainerMenu menu = placer.createMenu(1, player.getInventory(), player);
        if (menu == null) { helper.fail("the Placer has no menu", pos); return; }
        if (menu.getSlot(0).mayPlace(nested)) { helper.fail("the Placer's GUI takes a nested item", pos); return; }
        if (!menu.getSlot(0).mayPlace(loaded)) { helper.fail("the Placer's GUI refuses a pipe's item carrying its hopper", pos); return; }
        if (!net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, placer, loaded.copy(), Direction.UP).isEmpty()
                || placer.countItem(ModItems.MACHINE_PIPE.get()) != 1) {
            helper.fail("the Placer refused a pipe's item carrying its hopper", pos); return;
        }
        if (!com.ideomancer.ideomod.block.PlacerBlock.place(helper.getLevel(), helper.absolutePos(pos), Direction.UP)
                || !helper.getBlockState(target).is(ModBlocks.MACHINE_PIPE.get())
                || !(helper.getLevel().getBlockEntity(helper.absolutePos(target)) instanceof MachineFrameBlockEntity placed)
                || !placed.getItem(0).is(Items.HOPPER)) {
            helper.fail("the Placer did not place the pipe with its hopper (there: " + helper.getBlockState(target).getBlock() + ")", target); return;
        }
        helper.succeed();
    }

    /**
     * A world from before this rule can hold nested items. They load and save as they are, and the
     * machine still drops with them inside; the drop just cannot go into another machine slot.
     */
    @GameTest(template = EMPTY)
    public static void nestedItemsFromOldWorldsLoadButNestNoFurther(GameTestHelper helper) {
        BlockPos first = new BlockPos(1, 1, 2), second = new BlockPos(3, 1, 2), third = new BlockPos(5, 1, 2);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ItemStack loaded = loadedMachineItem(helper);
        for (BlockPos pos : new BlockPos[] {first, second, third}) helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        MachineFrameBlockEntity a = (MachineFrameBlockEntity) helper.getBlockEntity(first);
        a.setItem(0, loaded.copy());                       // as an old world has it: set directly, not through a slot
        MachineFrameBlockEntity b = (MachineFrameBlockEntity) helper.getBlockEntity(second);
        b.load(a.saveWithoutMetadata());
        if (!ItemStack.matches(b.getItem(0), loaded)) { helper.fail("saved and loaded, the nested item became " + b.getItem(0), second); return; }

        List<ItemStack> drops = Block.getDrops(helper.getBlockState(second), level, helper.absolutePos(second), b);
        if (drops.size() != 1 || !ItemStack.matches(slotItemCarriedBy(helper, drops.get(0)), loaded)) { helper.fail("the machine holding a nested item drops " + drops, second); return; }
        ItemStack nested = drops.get(0);
        if (com.ideomancer.ideomod.util.ContainerNesting.fitsInsideContainerItems(nested)) { helper.fail("an item nested two deep says it fits inside container items"); return; }
        MachineFrameBlockEntity c = (MachineFrameBlockEntity) helper.getBlockEntity(third);
        if (c.canPlaceItem(0, nested) || c.canPlaceItemThroughFace(0, nested, Direction.UP)) { helper.fail("a machine slot takes an item nested two deep", third); return; }
        helper.succeed();
    }

    /**
     * What every client near a machine is sent leaves out what only the open GUI shows: a Storage's
     * nine slots and a pipe's item in transit. Reading that update does not empty them. The machine
     * slot's item is still sent, but a nested one (an old world) goes without what it carries.
     */
    @GameTest(template = EMPTY)
    public static void machineUpdateTagsLeaveOutContents(GameTestHelper helper) {
        BlockPos storagePos = new BlockPos(1, 1, 2), pipePos = new BlockPos(3, 1, 2), basePos = new BlockPos(5, 1, 2);

        var storage = placeStorage(helper, storagePos, 5);
        net.minecraft.nbt.CompoundTag tag = storage.getUpdateTag();
        if (tag.contains("Storage")) { helper.fail("a Storage's update tag carries its contents: " + tag, storagePos); return; }
        storage.handleUpdateTag(tag);
        if (cobbleIn(storage) != 5 || !storage.getItem(0).is(Items.BARREL)) {
            helper.fail("reading its update tag left the Storage with " + cobbleIn(storage) + " cobblestone and " + storage.getItem(0) + " in its slot", storagePos); return;
        }
        net.minecraft.nbt.CompoundTag saved = storage.saveWithoutMetadata();
        storage.load(saved);
        if (cobbleIn(storage) != 5) { helper.fail("saved and loaded, the Storage holds " + cobbleIn(storage) + " cobblestone", storagePos); return; }

        helper.setBlock(pipePos, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(pipePos)).setItem(0, new ItemStack(Items.HOPPER));
        com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity pipe = (com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(pipePos);
        pipe.setTransitItem(new ItemStack(Items.IRON_INGOT, 3));
        tag = pipe.getUpdateTag();
        if (tag.contains("TransitItem")) { helper.fail("a pipe's update tag carries its item in transit: " + tag, pipePos); return; }
        pipe.handleUpdateTag(tag);
        if (pipe.getTransitItem().getCount() != 3 || !pipe.getItem(0).is(Items.HOPPER)) {
            helper.fail("reading its update tag left the pipe with " + pipe.getTransitItem() + " in transit and " + pipe.getItem(0) + " in its slot", pipePos); return;
        }

        helper.setBlock(basePos, ModBlocks.MACHINE_BLOCK.get());
        MachineFrameBlockEntity base = (MachineFrameBlockEntity) helper.getBlockEntity(basePos);
        base.setItem(0, loadedMachineItem(helper));     // nested, as an old world may hold
        tag = base.getUpdateTag();
        String sent = tag.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND).toString();
        if (!sent.contains("ideomod:machine_pipe") || sent.contains("minecraft:hopper")) {
            helper.fail("a nested slot item is sent to clients as " + sent, basePos); return;
        }
        helper.succeed();
    }

    // ==================== A moving block destroyed mid-move drops what it carries (2026-11-26) ====================

    /** The item stacks lying within 3 blocks of a test position, as sorted lines "id xN {carried data}". Pistons and redstone blocks (the test's own parts) are left out. */
    private static List<String> dropsNear(GameTestHelper helper, BlockPos pos, boolean remove) {
        var box = new net.minecraft.world.phys.AABB(helper.absolutePos(pos)).inflate(3);
        java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
        for (net.minecraft.world.entity.item.ItemEntity entity : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            ItemStack stack = entity.getItem();
            if (!stack.is(Items.PISTON) && !stack.is(Items.REDSTONE_BLOCK)) {
                net.minecraft.nbt.CompoundTag data = stack.getTagElement("BlockEntityTag");
                String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()) + (data == null ? "" : " " + data);
                counts.merge(key, stack.getCount(), Integer::sum);
            }
            if (remove) entity.discard();
        }
        List<String> lines = new ArrayList<>();
        counts.forEach((key, count) -> {
            int space = key.indexOf(' ');
            lines.add(space < 0 ? key + " x" + count : key.substring(0, space) + " x" + count + key.substring(space));
        });
        return lines;
    }

    /**
     * Destroys a block twice, standing still and while a piston is moving it, and expects the same
     * items on the ground both times (the block's item with what it carries, and what it spills),
     * once each, with no saved move data left behind.
     *
     * @param place    puts the block, with its contents, at a position
     * @param destroy  destroys the block at an absolute position (an explosion, a command's "destroy")
     * @param expected parts that must be among the dropped lines
     */
    private static void destroyedMidMoveDropsAsAtRest(GameTestHelper helper, java.util.function.Consumer<BlockPos> place,
                                                      java.util.function.Consumer<BlockPos> destroy, String... expected) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        String dimension = level.dimension().location().toString();
        List<List<String>> atRest = new ArrayList<>();
        boolean[] hit = {false}, armed = {false};

        for (int y = 0; y <= 4; y++) helper.setBlock(2, y, 3, Blocks.AIR);
        place.accept(to);
        helper.runAfterDelay(2, () -> destroy.accept(helper.absolutePos(to)));
        helper.runAfterDelay(8, () -> {
            atRest.add(dropsNear(helper, to, true));
            for (int y = 0; y <= 4; y++) helper.setBlock(2, y, 3, Blocks.AIR);
            place.accept(from);
            helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        });
        helper.runAfterDelay(10, () -> {
            dropsNear(helper, to, true);
            armed[0] = true;
            helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK);
        });
        helper.onEachTick(() -> {
            if (!armed[0] || hit[0]) return;
            BlockPos abs = helper.absolutePos(to);
            if (!(level.getBlockEntity(abs) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity)) return;
            hit[0] = true;
            destroy.accept(abs);
        });
        helper.runAfterDelay(24, () -> {
            if (!hit[0]) { helper.fail("never caught the block mid-move", to); return; }
            List<String> still = atRest.get(0), moving = dropsNear(helper, to, false);
            for (String part : expected) {
                if (still.stream().noneMatch(line -> line.contains(part))) { helper.fail("destroyed standing still it dropped " + still + ", expected " + part, to); return; }
            }
            if (!moving.equals(still)) { helper.fail("destroyed mid-move it dropped " + moving + "; standing still it drops " + still, to); return; }
            if (com.ideomancer.ideomod.block.movement.MovingBlockEntityData.hasPending(dimension, helper.absolutePos(to))) {
                helper.fail("the destroyed block's move data is still waiting", to); return;
            }
            if (!helper.getBlockState(to).isAir()) { helper.fail("the destroyed block is back: " + helper.getBlockState(to).getBlock(), to); return; }
            helper.succeed();
        });
    }

    /**
     * Blows up the block at a position, with every drop kept (TNT's kind of explosion).
     *
     * A block in mid-move has no blast resistance, so a real explosion small enough to stay inside
     * the test destroys it. The same block standing still withstands one that small, and a bigger
     * one would reach the tests around this one: it is handed the explosion's hit directly, the way
     * an explosion does for each block it destroys (drops collected, the block removed, the drops
     * popped out at the block).
     */
    private static void explodeAt(GameTestHelper helper, BlockPos abs) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        double x = abs.getX() + 0.5, y = abs.getY() + 0.5, z = abs.getZ() + 0.5;
        if (level.getBlockState(abs).is(Blocks.MOVING_PISTON)) {
            level.explode(null, x, y, z, 1.0F, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
            return;
        }
        net.minecraft.world.level.Explosion blast = new net.minecraft.world.level.Explosion(
                level, null, x, y, z, 1.0F, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        BlockState state = level.getBlockState(abs);
        List<ItemStack> drops = new ArrayList<>(state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(abs))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY,
                        state.hasBlockEntity() ? level.getBlockEntity(abs) : null)));
        state.onBlockExploded(level, abs, blast);
        for (ItemStack drop : drops) Block.popResource(level, abs, drop);
    }

    /** A Machine Pipe blown up while a piston moves it: the pipe's item with its hopper, and the item that was in transit. */
    @GameTest(template = EMPTY)
    public static void explodedMovingPipeDropsWhatItCarries(GameTestHelper helper) {
        destroyedMidMoveDropsAsAtRest(helper, pos -> {
            helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
            ((MachineFrameBlockEntity) helper.getBlockEntity(pos)).setItem(0, new ItemStack(Items.HOPPER));
            ((com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(pos)).setTransitItem(new ItemStack(Items.IRON_INGOT, 3));
        }, abs -> explodeAt(helper, abs), "ideomod:machine_pipe x1", "minecraft:hopper", "minecraft:iron_ingot x3");
    }

    /** A Machine Storage blown up while a piston moves it: the Storage's item with its barrel, and the items it held. */
    @GameTest(template = EMPTY)
    public static void explodedMovingStorageDropsWhatItCarries(GameTestHelper helper) {
        destroyedMidMoveDropsAsAtRest(helper, pos -> placeStorage(helper, pos, 7),
                abs -> explodeAt(helper, abs), "ideomod:machine_storage x1", "minecraft:barrel", "minecraft:cobblestone x7");
    }

    /** A framed block blown up while a piston moves it: the framed block's item with its inner block. */
    @GameTest(template = EMPTY)
    public static void explodedMovingFramedBlockDropsWithItsInnerBlock(GameTestHelper helper) {
        destroyedMidMoveDropsAsAtRest(helper, pos -> {
            helper.setBlock(pos, ModBlocks.IRON_FRAMED_BLOCK.get());
            ((FramedBlockEntity) helper.getBlockEntity(pos)).setInnerBlock(new ResourceLocation("minecraft", "stone"));
        }, abs -> explodeAt(helper, abs), "ideomod:iron_framed_block x1", "minecraft:stone");
    }

    /** A Placer blown up while a piston moves it: the Placer's item, and the items it held. */
    @GameTest(template = EMPTY)
    public static void explodedMovingPlacerDropsWhatItCarries(GameTestHelper helper) {
        destroyedMidMoveDropsAsAtRest(helper, pos -> {
            helper.setBlock(pos, placerFacing(Direction.NORTH));
            ((com.ideomancer.ideomod.block.PlacerBlockEntity) helper.getBlockEntity(pos)).setItem(4, new ItemStack(Items.GLASS, 7));
        }, abs -> explodeAt(helper, abs), "ideomod:placer x1", "minecraft:glass x7");
    }

    /** The same for a moving Machine Storage destroyed the way "/setblock ... destroy" and mobs that break blocks do it. */
    @GameTest(template = EMPTY)
    public static void destroyedMovingStorageDropsWhatItCarries(GameTestHelper helper) {
        destroyedMidMoveDropsAsAtRest(helper, pos -> placeStorage(helper, pos, 7),
                abs -> helper.getLevel().destroyBlock(abs, true), "ideomod:machine_storage x1", "minecraft:barrel", "minecraft:cobblestone x7");
    }

    /**
     * Other ends a move can come to. The piston broken mid-move: the block still lands, with what it
     * carries. The moving block replaced outright (a plain "/setblock"): nothing drops, as for any
     * block replaced that way, and no move data is left waiting for whatever is put there next.
     */
    @GameTest(template = EMPTY)
    public static void movingStorageWhosePistonBreaksOrThatIsReplaced(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        String dimension = level.dimension().location().toString();
        BlockPos[] to = {new BlockPos(1, 3, 3), new BlockPos(5, 3, 3)};
        boolean[] hit = {false, false};
        for (BlockPos landing : to) {
            for (int y = 0; y <= 4; y++) helper.setBlock(landing.getX(), y, 3, Blocks.AIR);
            placeStorage(helper, landing.below(), 7);
            helper.setBlock(landing.below(2), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        }
        helper.runAfterDelay(2, () -> { for (BlockPos landing : to) helper.setBlock(landing.below(3), Blocks.REDSTONE_BLOCK); });
        helper.onEachTick(() -> {
            for (int i = 0; i < 2; i++) {
                BlockPos abs = helper.absolutePos(to[i]);
                if (hit[i] || !(level.getBlockEntity(abs) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity)) continue;
                hit[i] = true;
                if (i == 0) level.destroyBlock(abs.below(2), true);          // the piston's base
                else level.setBlock(abs, Blocks.AIR.defaultBlockState(), 3); // the moving block itself
            }
        });
        helper.runAfterDelay(16, () -> {
            if (!hit[0] || !hit[1]) { helper.fail("never caught the Storages mid-move"); return; }
            if (!(level.getBlockEntity(helper.absolutePos(to[0])) instanceof com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity landed)
                    || cobbleIn(landed) != 7 || !landed.getItem(0).is(Items.BARREL)) {
                helper.fail("its piston broken mid-move, the Storage did not land with its contents (there: " + helper.getBlockState(to[0]).getBlock() + ")", to[0]); return;
            }
            if (!helper.getBlockState(to[1]).isAir()) { helper.fail("the replaced moving block is back: " + helper.getBlockState(to[1]).getBlock(), to[1]); return; }
            for (net.minecraft.world.entity.item.ItemEntity entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(to[1])).inflate(1.5))) {
                if (entity.getItem().is(ModItems.MACHINE_STORAGE.get()) || entity.getItem().is(Items.COBBLESTONE)) {
                    helper.fail("a moving block replaced outright dropped " + entity.getItem(), to[1]); return;
                }
            }
            if (com.ideomancer.ideomod.block.movement.MovingBlockEntityData.hasPending(dimension, helper.absolutePos(to[1]))) {
                helper.fail("the replaced block's move data is still waiting", to[1]); return;
            }
            helper.succeed();
        });
    }

    // ==================== Known Issue #6 ====================

    /** The ring of Pulsers, in signal order, around a 3x3 square at y=1 (z 2..4). */
    private static final int[][] RING = {
            {1, 2}, {2, 2}, {3, 2}, {3, 3}, {3, 4}, {2, 4}, {1, 4}, {1, 3}
    };

    /**
     * A pulse circulating a ring of 8 Pulsers keeps stepping one block at a time
     * when a piston shoves the whole ring sideways mid-loop: no block fires out
     * of turn ("jump"), and the pulse doesn't die.
     *
     * The piston pushes a glass block into the ring (glass doesn't carry
     * redstone, so the Pulsers can't fire the piston themselves); the Pulsers
     * stick to each other, so the whole ring moves +z by one.
     */
    // The piston fires at four consecutive ticks, so the move lands at every
    // point of a Pulser's 2-tick pulse and the 2-tick hand-off between Pulsers.
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void pulseRingMovedByPistonAtTick8(GameTestHelper helper) { pulseRingMovedByPiston(helper, 8); }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void pulseRingMovedByPistonAtTick9(GameTestHelper helper) { pulseRingMovedByPiston(helper, 9); }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void pulseRingMovedByPistonAtTick10(GameTestHelper helper) { pulseRingMovedByPiston(helper, 10); }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void pulseRingMovedByPistonAtTick11(GameTestHelper helper) { pulseRingMovedByPiston(helper, 11); }

    private static void pulseRingMovedByPiston(GameTestHelper helper, int pistonTick) {
        BlockState pulser = ModBlocks.MACHINE_PULSER.get().defaultBlockState();
        for (int[] p : RING) {
            helper.setBlock(p[0], 1, p[1], pulser);
        }
        helper.setBlock(2, 1, 1, Blocks.GLASS);
        helper.setBlock(2, 1, 0, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.SOUTH));

        // Seed a one-way pulse: Pulser 0 on, as if it was fired by Pulser 7.
        BlockPos first = helper.absolutePos(new BlockPos(RING[0][0], 1, RING[0][1]));
        BlockPos last = helper.absolutePos(new BlockPos(RING[7][0], 1, RING[7][1]));
        if (helper.getLevel().getBlockEntity(first) instanceof MachineFrameBlockEntity be) {
            be.setInputFace(directionTo(first, last));
            be.setInputWasLow(false);
            be.setPulserTicksRemaining(2);
        }
        helper.getLevel().setBlock(first, pulser.setValue(MachinePulserBlock.POWERED, true), 3);
        for (Direction d : Direction.values()) {
            helper.getLevel().updateNeighborsAt(first.relative(d), ModBlocks.MACHINE_PULSER.get());
        }
        helper.getLevel().scheduleTick(first, ModBlocks.MACHINE_PULSER.get(), 1);

        List<Integer> firings = new ArrayList<>();   // ring index, each time a Pulser turns on
        boolean[] wasOn = new boolean[RING.length];
        wasOn[0] = true;
        firings.add(0);
        int[] maxOn = {0};

        helper.onEachTick(() -> {
            // Where is the ring? The glass shows it: before the push, or after.
            // While the blocks are in transit there is nothing to read.
            int dz;
            if (helper.getBlockState(new BlockPos(2, 1, 1)).is(Blocks.GLASS)) dz = 0;
            else if (helper.getBlockState(new BlockPos(2, 1, 2)).is(Blocks.GLASS)) dz = 1;
            else { if (TRACE) Ideomod.LOGGER.info("[TRACE p{} t={}] in transit", pistonTick, helper.getTick()); return; }
            int on = 0;
            for (int i = 0; i < RING.length; i++) {
                boolean now = isPoweredPulser(helper, i, dz);
                if (now) on++;
                if (now && !wasOn[i]) firings.add(i);
                if (TRACE) {
                    BlockPos tp = helper.absolutePos(new BlockPos(RING[i][0], 1, RING[i][1] + dz));
                    if (helper.getLevel().getBlockEntity(tp) instanceof MachineFrameBlockEntity tbe) {
                        Ideomod.LOGGER.info("[TRACE p{} t={} dz={}] #{} {} on={} in={} low={} left={}", pistonTick, helper.getTick(), dz, i, tp.toShortString(), now,
                                tbe.getInputFace(), tbe.isInputWasLow(), tbe.getPulserTicksRemaining());
                    }
                }
                wasOn[i] = now;
            }
            maxOn[0] = Math.max(maxOn[0], on);
        });

        helper.runAfterDelay(pistonTick, () -> helper.setBlock(1, 1, 0, Blocks.REDSTONE_BLOCK)); // fire the piston

        helper.runAfterDelay(80, () -> {
            boolean moved = helper.getBlockState(new BlockPos(2, 1, 2)).is(Blocks.GLASS);
            if (!moved) {
                helper.fail("The ring did not move: " + firings);
                return;
            }
            for (int k = 1; k < firings.size(); k++) {
                int expected = (firings.get(k - 1) + 1) % RING.length;
                if (firings.get(k) != expected) {
                    helper.fail("Pulse jumped: fired " + firings.get(k) + " after " + firings.get(k - 1)
                            + " (expected " + expected + "). Order: " + firings);
                    return;
                }
            }
            if (firings.size() < RING.length + 4) {
                helper.fail("Pulse died after the move. Order: " + firings);
                return;
            }
            if (maxOn[0] > 2) {
                helper.fail("Up to " + maxOn[0] + " Pulsers on at once. Order: " + firings);
                return;
            }
            Ideomod.LOGGER.info("[GameTest] pulse ring (piston at t={}) order: {}", pistonTick, firings);
            helper.succeed();
        });
    }


    // ==================== Machine Base look ====================

    /**
     * The Machine Base shows POWERED (the Ideomancer's "inactive" texture) while it has
     * redstone power and goes back when the power is removed. Display only:
     * FrameActivation reads the redstone level itself.
     */
    @GameTest(template = EMPTY)
    public static void machineFrameShowsPower(GameTestHelper helper) {
        BlockPos frame = new BlockPos(2, 1, 2);
        BlockPos power = new BlockPos(3, 1, 2);
        helper.setBlock(frame, ModBlocks.MACHINE_BLOCK.get());
        helper.runAfterDelay(2, () -> {
            if (helper.getBlockState(frame).getValue(MachineFrameBlock.POWERED)) {
                helper.fail("Machine Base shows powered with no power", frame);
                return;
            }
            helper.setBlock(power, Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(4, () -> {
            if (!helper.getBlockState(frame).getValue(MachineFrameBlock.POWERED)) {
                helper.fail("Machine Base did not show powered next to a redstone block", frame);
                return;
            }
            helper.setBlock(power, Blocks.AIR);
        });
        helper.runAfterDelay(6, () -> {
            if (helper.getBlockState(frame).getValue(MachineFrameBlock.POWERED)) helper.fail("Machine Base stayed powered after the power was removed", frame);
            else helper.succeed();
        });
    }

    // ==================== Frame metals ====================

    /**
     * A copper frame touching both an iron frame and a copper path from the same
     * Machine Base must still activate. Before the fix the iron neighbour got to
     * it first (the UP seed is processed before SOUTH), marked its spot as reached
     * with an iron-only signal, and the real copper signal was then skipped.
     *
     *   y=2:  [iron I] [copper C]       M = Machine Base (2,1,2), I above it,
     *   y=1:  [M]      [copper K]       K south of M, C above K and south of I.
     */
    @GameTest(template = EMPTY)
    public static void copperFrameBesideIronStillActivates(GameTestHelper helper) {
        BlockPos m = new BlockPos(2, 1, 2), iron = new BlockPos(2, 2, 2);
        BlockPos k = new BlockPos(2, 1, 3), c = new BlockPos(2, 2, 3);
        helper.setBlock(iron, ModBlocks.IRON_FRAME.get());
        helper.setBlock(k, ModBlocks.COPPER_FRAME.get());
        helper.setBlock(c, ModBlocks.COPPER_FRAME.get());
        helper.setBlock(m, ModBlocks.MACHINE_BLOCK.get());
        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(k).getValue(FrameBlock.ACTIVE)) { helper.fail("copper frame next to the Machine Base is off", k); return; }
            if (!helper.getBlockState(iron).getValue(FrameBlock.ACTIVE)) { helper.fail("iron frame next to the Machine Base is off", iron); return; }
            if (!helper.getBlockState(c).getValue(FrameBlock.ACTIVE)) { helper.fail("copper frame reachable by copper stayed off beside an iron frame", c); return; }
            helper.succeed();
        });
    }

    // ==================== Transmitter strength ====================

    /**
     * Machine redstone blocks read a Transmitter receiver at its real strength
     * (source 15 -> receiver 14), not the rough "1" of getRedstoneOutput().
     */
    @GameTest(template = EMPTY)
    public static void machinesReadTransmitterStrength(GameTestHelper helper) {
        BlockPos power = new BlockPos(0, 1, 2), source = new BlockPos(1, 1, 2), receiver = new BlockPos(4, 1, 2);
        for (BlockPos p : new BlockPos[]{source, receiver}) {
            helper.setBlock(p, ModBlocks.MACHINE_TRANSMITTER.get());
            if (helper.getBlockEntity(p) instanceof MachineFrameBlockEntity be) be.setItemDirect(new ItemStack(ModBlocks.ODDSTONE.get()));
        }
        helper.runAfterDelay(2, () -> helper.setBlock(power, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(10, () -> {
            BlockPos reader = helper.absolutePos(receiver.east());
            int seen = MachineRedstoneHelper.getIncomingSignalFromFace(helper.getLevel(), reader, Direction.WEST, new ThreadLocal<>());
            if (seen != 14) helper.fail("a machine next to the receiver reads " + seen + ", expected 14", receiver);
            else helper.succeed();
        });
    }

    // ==================== Machine Drill (the Ideomancer, 2026-11-06) ====================

    /** Puts a Machine Base at pos with the given pickaxe in its slot; it should become a Machine Drill. */
    private static MachineFrameBlockEntity placeDrill(GameTestHelper helper, BlockPos pos, ItemStack pickaxe) {
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        if (helper.getBlockEntity(pos) instanceof MachineFrameBlockEntity base) base.setItem(0, pickaxe);
        return helper.getBlockEntity(pos) instanceof MachineFrameBlockEntity be ? be : null;
    }

    /** Any pickaxe in a Machine Base's slot makes it a Machine Drill. */
    @GameTest(template = EMPTY)
    public static void pickaxeMakesAMachineDrill(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        placeDrill(helper, pos, new ItemStack(Items.STONE_PICKAXE));
        if (helper.getBlockState(pos).is(ModBlocks.MACHINE_DRILL.get())) helper.succeed();
        else helper.fail("a Machine Base with a pickaxe is " + helper.getBlockState(pos), pos);
    }

    /**
     * A signal on the west face mines the 3x3 on the east face, one point of wear per block cut.
     * An iron pickaxe cannot cut the obsidian in the middle, so it stays and costs nothing.
     */
    @GameTest(template = EMPTY)
    public static void machineDrillMinesOppositeTheSignal(GameTestHelper helper) {
        BlockPos drill = new BlockPos(2, 2, 3);
        for (int y = 1; y <= 3; y++) for (int z = 2; z <= 4; z++) helper.setBlock(3, y, z, Blocks.STONE);
        helper.setBlock(3, 2, 3, Blocks.OBSIDIAN);
        helper.setBlock(1, 2, 2, Blocks.STONE); // a block on the signal side, which must not be touched
        placeDrill(helper, drill, new ItemStack(Items.IRON_PICKAXE));
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(20, () -> {
            for (int y = 1; y <= 3; y++) for (int z = 2; z <= 4; z++) {
                BlockPos p = new BlockPos(3, y, z);
                boolean middle = y == 2 && z == 3;
                if (middle && !helper.getBlockState(p).is(Blocks.OBSIDIAN)) { helper.fail("an iron pickaxe cut obsidian", p); return; }
                if (!middle && !helper.getBlockState(p).isAir()) { helper.fail("this block was not mined", p); return; }
            }
            if (!helper.getBlockState(new BlockPos(1, 2, 2)).is(Blocks.STONE)) { helper.fail("the Drill mined the signal side", new BlockPos(1, 2, 2)); return; }
            if (!(helper.getBlockEntity(drill) instanceof MachineFrameBlockEntity be)) { helper.fail("the Drill is gone", drill); return; }
            int wear = be.getSpecializationItem().getDamageValue();
            if (wear != 8) { helper.fail("pickaxe wear should be 8 (8 blocks cut), is " + wear, drill); return; }
            helper.succeed();
        });
    }

    /** A cut takes as long as mining by hand: stone with an iron pickaxe is 8 ticks, so it is still there 3 ticks in. */
    @GameTest(template = EMPTY)
    public static void machineDrillTakesMiningTime(GameTestHelper helper) {
        BlockPos drill = new BlockPos(2, 2, 3);
        BlockPos stone = new BlockPos(3, 2, 3);
        helper.setBlock(stone, Blocks.STONE);
        placeDrill(helper, drill, new ItemStack(Items.IRON_PICKAXE));
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(5, () -> {
            if (!helper.getBlockState(stone).is(Blocks.STONE)) helper.fail("the stone broke at once; a cut should take time", stone);
        });
        helper.runAfterDelay(16, () -> {
            if (helper.getBlockState(stone).isAir()) helper.succeed();
            else helper.fail("the stone was not mined in time", stone);
        });
    }

    /** It needs a constant signal: taking the signal away part-way stops the cut, and the block stays. */
    @GameTest(template = EMPTY)
    public static void machineDrillStopsWhenTheSignalGoes(GameTestHelper helper) {
        BlockPos stone = new BlockPos(3, 2, 3);
        helper.setBlock(stone, Blocks.STONE);
        placeDrill(helper, new BlockPos(2, 2, 3), new ItemStack(Items.WOODEN_PICKAXE)); // stone: 23 ticks
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(10, () -> helper.setBlock(1, 2, 3, Blocks.AIR));
        helper.runAfterDelay(40, () -> {
            if (helper.getBlockState(stone).is(Blocks.STONE)) helper.succeed();
            else helper.fail("the cut went on after the signal stopped", stone);
        });
    }

    /** While the signal lasts it keeps cutting: a block put back in front is cut too. */
    @GameTest(template = EMPTY)
    public static void machineDrillKeepsCuttingWhilePowered(GameTestHelper helper) {
        BlockPos stone = new BlockPos(3, 2, 3);
        helper.setBlock(stone, Blocks.STONE);
        placeDrill(helper, new BlockPos(2, 2, 3), new ItemStack(Items.IRON_PICKAXE)); // stone: 8 ticks
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(16, () -> {
            if (!helper.getBlockState(stone).isAir()) helper.fail("the first stone was not cut", stone);
            helper.setBlock(stone, Blocks.STONE);
        });
        helper.runAfterDelay(30, () -> {
            if (helper.getBlockState(stone).isAir()) helper.succeed();
            else helper.fail("the stone put back was not cut while the signal stayed on", stone);
        });
    }

    /** While it is cutting, a piston cannot move the Drill (obsidian with a diamond pickaxe takes 188 ticks). */
    @GameTest(template = EMPTY)
    public static void drillingDrillCannotBePushed(GameTestHelper helper) {
        BlockPos drill = new BlockPos(2, 2, 3);
        helper.setBlock(3, 2, 3, Blocks.OBSIDIAN);
        placeDrill(helper, drill, new ItemStack(Items.DIAMOND_PICKAXE));
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(4, () -> helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP)));
        helper.runAfterDelay(5, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(12, () -> {
            if (!helper.getBlockState(drill).is(ModBlocks.MACHINE_DRILL.get())) { helper.fail("the Drill was moved while cutting", drill); return; }
            if (!helper.getBlockState(new BlockPos(3, 2, 3)).is(Blocks.OBSIDIAN)) { helper.fail("the obsidian broke far too soon", new BlockPos(3, 2, 3)); return; }
            helper.succeed();
        });
    }

    /** When the pickaxe breaks, the slot empties and the Drill is a Machine Base again. */
    @GameTest(template = EMPTY)
    public static void brokenPickaxeTurnsTheDrillBackIntoABase(GameTestHelper helper) {
        BlockPos drill = new BlockPos(2, 2, 3);
        helper.setBlock(3, 2, 3, Blocks.STONE);
        ItemStack worn = new ItemStack(Items.WOODEN_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 1); // one use left
        placeDrill(helper, drill, worn);
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(40, () -> {
            if (!helper.getBlockState(new BlockPos(3, 2, 3)).isAir()) { helper.fail("the last use did not mine", new BlockPos(3, 2, 3)); return; }
            if (helper.getBlockState(drill).is(ModBlocks.MACHINE_BLOCK.get())
                    && helper.getBlockEntity(drill) instanceof MachineFrameBlockEntity be && be.getSpecializationItem().isEmpty()) {
                helper.succeed();
            } else {
                helper.fail("after the pickaxe broke the block is " + helper.getBlockState(drill), drill);
            }
        });
    }

    // ==================== Oddstone walls, stairs and slabs (the Ideomancer, 2026-11-05) ====================

    private static Block[] oddstoneShapes() {
        return new Block[] {
                ModBlocks.ODDSTONE_WALL.get(), ModBlocks.ODDSTONE_STAIRS.get(), ModBlocks.ODDSTONE_SLAB.get(),
                ModBlocks.COBBLED_ODDSTONE_WALL.get(), ModBlocks.COBBLED_ODDSTONE_STAIRS.get(), ModBlocks.COBBLED_ODDSTONE_SLAB.get(),
                ModBlocks.ODDSTONE_BRICK_WALL.get(), ModBlocks.ODDSTONE_BRICK_STAIRS.get(), ModBlocks.ODDSTONE_BRICK_SLAB.get() };
    }

    /** Land mobs avoid every Oddstone wall, stairs and slab, as they do the full blocks. */
    @GameTest(template = EMPTY)
    public static void landMobsAvoidOddstoneShapes(GameTestHelper helper) {
        net.minecraft.world.entity.Mob zombie = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, 4, 1, 4);
        BlockPos rel = new BlockPos(1, 1, 1);
        BlockPos abs = helper.absolutePos(rel);
        for (Block shape : oddstoneShapes()) {
            helper.setBlock(rel, shape);
            BlockState state = helper.getBlockState(rel);
            net.minecraft.world.level.pathfinder.BlockPathTypes on =
                    state.getBlockPathType(helper.getLevel(), abs, zombie);
            net.minecraft.world.level.pathfinder.BlockPathTypes beside =
                    state.getAdjacentBlockPathType(helper.getLevel(), abs, zombie,
                            net.minecraft.world.level.pathfinder.BlockPathTypes.OPEN);
            if (on != net.minecraft.world.level.pathfinder.BlockPathTypes.DAMAGE_OTHER
                    || beside != net.minecraft.world.level.pathfinder.BlockPathTypes.DANGER_OTHER) {
                zombie.discard();
                helper.fail("a zombie does not avoid " + shape + " (on: " + on + ", beside: " + beside + ")", rel);
                return;
            }
        }
        zombie.discard();
        helper.succeed();
    }

    /** A double Oddstone slab of each kind does not carry redstone: a repeater into it does not light a lamp behind it. */
    @GameTest(template = EMPTY)
    public static void doubleOddstoneSlabsDoNotCarryRedstone(GameTestHelper helper) {
        Block[] slabs = { ModBlocks.ODDSTONE_SLAB.get(), ModBlocks.COBBLED_ODDSTONE_SLAB.get(), ModBlocks.ODDSTONE_BRICK_SLAB.get() };
        for (int x = 0; x <= 5; x++) for (int z = 0; z <= 5; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        for (int i = 0; i < slabs.length; i++) {
            int z = i * 2;
            helper.setBlock(3, 1, z, slabs[i].defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
            helper.setBlock(4, 1, z, Blocks.REDSTONE_LAMP);
            helper.setBlock(2, 1, z, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST));
            helper.setBlock(1, 1, z, Blocks.REDSTONE_BLOCK);
        }
        helper.runAfterDelay(8, () -> {
            for (int i = 0; i < slabs.length; i++) {
                int z = i * 2;
                if (!helper.getBlockState(new BlockPos(2, 1, z)).getValue(RepeaterBlock.POWERED)) {
                    helper.fail("test set-up: the repeater is not powered", new BlockPos(2, 1, z));
                    return;
                }
                if (helper.getBlockState(new BlockPos(4, 1, z)).getValue(RedstoneLampBlock.LIT)) {
                    helper.fail("a double " + slabs[i] + " carried redstone to the lamp", new BlockPos(3, 1, z));
                    return;
                }
            }
            helper.succeed();
        });
    }

    /** An Oddstone slab grabs slime by contact, as the full blocks do: the slime moves with it. */
    @GameTest(template = EMPTY)
    public static void oddstoneSlabGrabsSlime(GameTestHelper helper) {
        helper.setBlock(0, 2, 1, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(1, 2, 1, ModBlocks.ODDSTONE_SLAB.get());
        helper.setBlock(1, 2, 2, Blocks.SLIME_BLOCK);
        helper.runAfterDelay(2, () -> helper.setBlock(0, 2, 0, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            boolean slabMoved = helper.getBlockState(new BlockPos(2, 2, 1)).is(ModBlocks.ODDSTONE_SLAB.get());
            boolean slimeCame = helper.getBlockState(new BlockPos(2, 2, 2)).is(Blocks.SLIME_BLOCK);
            if (slabMoved && slimeCame) helper.succeed();
            else helper.fail("slab moved=" + slabMoved + ", slime came along=" + slimeCame, new BlockPos(1, 2, 2));
        });
    }

    /** Slime cannot grab Oddstone stairs, as it cannot grab the full blocks: the stairs stay put. */
    @GameTest(template = EMPTY)
    public static void slimeCannotGrabOddstoneStairs(GameTestHelper helper) {
        helper.setBlock(0, 2, 1, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(1, 2, 1, Blocks.SLIME_BLOCK);
        helper.setBlock(1, 2, 2, ModBlocks.COBBLED_ODDSTONE_STAIRS.get());
        helper.runAfterDelay(2, () -> helper.setBlock(0, 2, 0, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            boolean slimeMoved = helper.getBlockState(new BlockPos(2, 2, 1)).is(Blocks.SLIME_BLOCK);
            boolean stairsStayed = helper.getBlockState(new BlockPos(1, 2, 2)).is(ModBlocks.COBBLED_ODDSTONE_STAIRS.get());
            if (slimeMoved && stairsStayed) helper.succeed();
            else helper.fail("slime moved=" + slimeMoved + ", stairs stayed=" + stairsStayed, new BlockPos(1, 2, 2));
        });
    }

    // ==================== Repulser and Attractor targets ====================

    /** The Repulser pushes any Oddstone block, not only plain Oddstone: here Cobbled Oddstone. */
    @GameTest(template = EMPTY)
    public static void repulserPushesCobbledOddstone(GameTestHelper helper) {
        helper.setBlock(0, 1, 1, ModBlocks.ODDSTONE_REPULSER.get().defaultBlockState()
                .setValue(AbstractRangedPistonBlock.FACING, Direction.EAST));
        helper.setBlock(3, 1, 1, ModBlocks.COBBLED_ODDSTONE.get());
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 0, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            if (helper.getBlockState(new BlockPos(4, 1, 1)).is(ModBlocks.COBBLED_ODDSTONE.get())
                    && helper.getBlockState(new BlockPos(3, 1, 1)).isAir()) helper.succeed();
            else helper.fail("Repulser did not push the Cobbled Oddstone one block", new BlockPos(3, 1, 1));
        });
    }

    /** The Attractor pulls any Oddstone block: here an Oddstone Brick Slab. */
    @GameTest(template = EMPTY)
    public static void attractorPullsOddstoneBrickSlab(GameTestHelper helper) {
        helper.setBlock(0, 1, 1, ModBlocks.ODDSTONE_ATTRACTOR.get().defaultBlockState()
                .setValue(AbstractRangedPistonBlock.FACING, Direction.EAST));
        helper.setBlock(4, 1, 1, ModBlocks.ODDSTONE_BRICK_SLAB.get());
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 0, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            if (helper.getBlockState(new BlockPos(3, 1, 1)).is(ModBlocks.ODDSTONE_BRICK_SLAB.get())
                    && helper.getBlockState(new BlockPos(4, 1, 1)).isAir()) helper.succeed();
            else helper.fail("Attractor did not pull the Oddstone Brick Slab one block", new BlockPos(4, 1, 1));
        });
    }

    // ==================== Sympathetic links and the push limit ====================
    // Run in their own batch: they lower the global push limit to 3 (a 7x7 test area cannot
    // hold 12-block lines) and must not overlap other tests that move bigger groups.

    // read once, before any test lowers it: both tests in the batch run at the same time
    private static final int CONFIGURED_PUSH_LIMIT = IdeomodConfig.getBasePushLimit();

    private static int setBasePushLimit(int limit) {
        try {
            java.lang.reflect.Field f = IdeomodConfig.class.getDeclaredField("basePushLimit");
            f.setAccessible(true);
            int old = f.getInt(null);
            f.setInt(null, limit);
            return old;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A linked Oddstone that would itself take the move over the limit is left behind;
     * the rest of the move goes ahead. Limit 3: piston -> [Oddstone A][stone][stone] is 3;
     * Oddstone B, linked 3 blocks south of A, would be the 4th.
     */
    @GameTest(template = EMPTY, batch = "pushlimit")
    public static void linkedOddstoneOverLimitIsLeftBehind(GameTestHelper helper) {
        setBasePushLimit(3);
        helper.setBlock(0, 1, 1, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(1, 1, 1, ModBlocks.ODDSTONE.get());
        helper.setBlock(2, 1, 1, Blocks.STONE);
        helper.setBlock(3, 1, 1, Blocks.STONE);
        helper.setBlock(1, 1, 4, ModBlocks.ODDSTONE.get());
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 0, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            setBasePushLimit(CONFIGURED_PUSH_LIMIT);
            if (!helper.getBlockState(new BlockPos(2, 1, 1)).is(ModBlocks.ODDSTONE.get())
                    || !helper.getBlockState(new BlockPos(4, 1, 1)).is(Blocks.STONE)) {
                helper.fail("the main push (3 blocks, at the limit) did not happen", new BlockPos(1, 1, 1));
            } else if (!helper.getBlockState(new BlockPos(1, 1, 4)).is(ModBlocks.ODDSTONE.get())) {
                helper.fail("the linked Oddstone over the limit moved instead of being left behind", new BlockPos(1, 1, 4));
            } else {
                helper.succeed();
            }
        });
    }

    /**
     * A linked Oddstone that would push blocks over the limit makes the whole move fail,
     * as a vanilla piston refuses. Limit 3: Oddstone A alone, but Oddstone B (linked) has
     * three stones in front of it: B's line alone is 4.
     */
    @GameTest(template = EMPTY, batch = "pushlimit")
    public static void linkedOddstonePushingOverLimitFailsTheMove(GameTestHelper helper) {
        setBasePushLimit(3);
        helper.setBlock(0, 1, 1, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(1, 1, 1, ModBlocks.ODDSTONE.get());
        helper.setBlock(1, 1, 4, ModBlocks.ODDSTONE.get());
        helper.setBlock(2, 1, 4, Blocks.STONE);
        helper.setBlock(3, 1, 4, Blocks.STONE);
        helper.setBlock(4, 1, 4, Blocks.STONE);
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 0, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            setBasePushLimit(CONFIGURED_PUSH_LIMIT);
            boolean aStayed = helper.getBlockState(new BlockPos(1, 1, 1)).is(ModBlocks.ODDSTONE.get());
            boolean bStayed = helper.getBlockState(new BlockPos(1, 1, 4)).is(ModBlocks.ODDSTONE.get());
            boolean extended = helper.getBlockState(new BlockPos(0, 1, 1)).getValue(PistonBaseBlock.EXTENDED);
            if (aStayed && bStayed && !extended) helper.succeed();
            else helper.fail("move should have failed: A stayed=" + aStayed + ", B stayed=" + bStayed
                    + ", piston extended=" + extended, new BlockPos(1, 1, 1));
        });
    }

    // ==================== Machine Counter (2026-10-25) ====================

    /**
     * N = 3: six input pulses give two output pulses, on the 3rd and the 6th. A Toggle behind the
     * Counter shows them: on after pulse 3, still on after 5, off after 6.
     *
     *   [redstone block, pulsed] [Counter] [Toggle]
     */
    @GameTest(template = EMPTY, timeoutTicks = 120)
    public static void counterFiresEveryNthPulse(GameTestHelper helper) {
        BlockPos power = new BlockPos(1, 1, 2), counter = new BlockPos(2, 1, 2), toggle = new BlockPos(3, 1, 2);
        for (int x = 0; x <= 4; x++) helper.setBlock(x, 1, 2, Blocks.AIR);
        helper.setBlock(counter, ModBlocks.MACHINE_COUNTER.get());
        helper.setBlock(toggle, ModBlocks.MACHINE_TOGGLE.get());
        if (!(helper.getBlockEntity(counter) instanceof MachineFrameBlockEntity c)
                || !(helper.getBlockEntity(toggle) instanceof MachineFrameBlockEntity t)) { helper.fail("no block entities"); return; }
        c.setItemDirect(new ItemStack(Items.NOTE_BLOCK));
        c.setCounterTarget(3);
        c.setInputWasLow(true);
        t.setInputWasLow(true);
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            int start = 5 + i * 10;
            helper.runAfterDelay(start, () -> helper.setBlock(power, Blocks.REDSTONE_BLOCK));
            helper.runAfterDelay(start + 5, () -> helper.setBlock(power, Blocks.AIR));
            int pulse = i + 1;
            helper.runAfterDelay(start + 9, () -> {
                boolean on = helper.getBlockState(toggle).getValue(com.ideomancer.ideomod.block.machine.MachineToggleBlock.POWERED);
                boolean expect = pulse >= 3 && pulse < 6;
                if (on != expect) problems.add("after pulse " + pulse + " the Toggle is " + (on ? "on" : "off") + " (count " + c.getCounterCount() + ")");
            });
        }
        helper.runAfterDelay(70, () -> {
            if (c.getCounterCount() != 0) problems.add("count left at " + c.getCounterCount());
            if (problems.isEmpty()) helper.succeed(); else helper.fail(String.join("; ", problems));
        });
    }

    /** A piston moves a Counter part-way through its count; the count and N travel with it. */
    @GameTest(template = EMPTY)
    public static void counterKeepsItsCountWhenMoved(GameTestHelper helper) {
        for (int x = 0; x <= 4; x++) helper.setBlock(x, 1, 2, Blocks.AIR);
        helper.setBlock(1, 1, 2, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(2, 1, 2, ModBlocks.MACHINE_COUNTER.get());
        if (helper.getBlockEntity(new BlockPos(2, 1, 2)) instanceof MachineFrameBlockEntity c) {
            c.setItemDirect(new ItemStack(Items.NOTE_BLOCK));
            c.setCounterTarget(19);
            c.setCounterCount(7);
        }
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            BlockPos moved = new BlockPos(3, 1, 2);
            if (!(helper.getBlockEntity(moved) instanceof MachineFrameBlockEntity c) || !helper.getBlockState(moved).is(ModBlocks.MACHINE_COUNTER.get())) {
                helper.fail("Counter not moved", moved); return;
            }
            if (c.getCounterTarget() != 19 || c.getCounterCount() != 7) { helper.fail("after the move: " + c.getCounterCount() + " of " + c.getCounterTarget(), moved); return; }
            helper.succeed();
        });
    }

    /** A Note Block in a Machine Base makes a Machine Counter. */
    @GameTest(template = EMPTY)
    public static void noteBlockMakesACounter(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        if (helper.getBlockEntity(pos) instanceof MachineFrameBlockEntity be) be.setItem(0, new ItemStack(Items.NOTE_BLOCK));
        helper.runAfterDelay(1, () -> {
            if (helper.getBlockState(pos).is(ModBlocks.MACHINE_COUNTER.get())) helper.succeed();
            else helper.fail("a Machine Base given a Note Block became " + helper.getBlockState(pos).getBlock(), pos);
        });
    }

    /**
     * A powered Machine Base does not pass redstone on (the Ideomancer's call): a lamp behind it
     * stays dark. Control lane: stone does carry it.
     *
     *   [lamp] [Machine Base / stone] [repeater, pointing west] [redstone block]
     */
    @GameTest(template = EMPTY)
    public static void machineFrameDoesNotCarryRedstone(GameTestHelper helper) {
        BlockState repeater = Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.EAST);
        net.minecraft.world.level.block.Block[] middles = {ModBlocks.MACHINE_BLOCK.get(), Blocks.STONE};
        for (int lane = 0; lane < 2; lane++) {
            int z = 1 + lane * 2;
            for (int x = 0; x <= 5; x++) { helper.setBlock(x, 0, z, Blocks.STONE); helper.setBlock(x, 1, z, Blocks.AIR); } // the repeater needs a floor
            helper.setBlock(1, 1, z, Blocks.REDSTONE_LAMP);
            helper.setBlock(2, 1, z, middles[lane]);
            helper.setBlock(3, 1, z, repeater);
            helper.setBlock(4, 1, z, Blocks.REDSTONE_BLOCK);
        }
        helper.runAfterDelay(6, () -> {
            if (!helper.getBlockState(new BlockPos(1, 1, 3)).getValue(RedstoneLampBlock.LIT)) { helper.fail("control: stone should light its lamp"); return; }
            if (helper.getBlockState(new BlockPos(1, 1, 1)).getValue(RedstoneLampBlock.LIT)) { helper.fail("a powered Machine Base lit the lamp behind it"); return; }
            if (!helper.getBlockState(new BlockPos(2, 1, 1)).getValue(MachineFrameBlock.POWERED)) { helper.fail("the Machine Base should still see the power itself"); return; }
            helper.succeed();
        });
    }

    // ==================== Placer (2026-10-25) ====================

    private static net.minecraft.world.level.block.state.BlockState placerFacing(Direction d) {
        return ModBlocks.PLACER.get().defaultBlockState().setValue(com.ideomancer.ideomod.block.PlacerBlock.FACING, d);
    }

    /**
     * Each rising edge places one block from the first slot holding a block (an empty slot
     * and a stick are skipped), and nothing while the space in front is taken.
     *
     *   [redstone block] [Placer, facing east] [target]
     */
    @GameTest(template = EMPTY, timeoutTicks = 120)
    public static void placerPlacesFromFirstBlockSlot(GameTestHelper helper) {
        BlockPos placer = new BlockPos(1, 1, 2), target = new BlockPos(2, 1, 2), power = new BlockPos(0, 1, 2);
        for (int x = 0; x <= 3; x++) helper.setBlock(x, 1, 2, Blocks.AIR); // the empty template does not clear what a test before left here
        helper.setBlock(placer, placerFacing(Direction.EAST));
        if (!(helper.getBlockEntity(placer) instanceof com.ideomancer.ideomod.block.PlacerBlockEntity be)) { helper.fail("no Placer block entity", placer); return; }
        be.setItem(1, new ItemStack(Items.STICK));
        be.setItem(2, new ItemStack(Items.STONE, 2));
        be.setItem(3, new ItemStack(Items.OAK_LOG));
        List<String> problems = new ArrayList<>();
        // runAfterDelay keys its schedule by the Runnable, so each call needs its own lambda
        java.util.function.IntConsumer on = t -> helper.runAfterDelay(t, () -> helper.setBlock(power, Blocks.REDSTONE_BLOCK));
        java.util.function.IntConsumer off = t -> helper.runAfterDelay(t, () -> helper.setBlock(power, Blocks.AIR));
        on.accept(5);
        helper.runAfterDelay(15, () -> {
            if (!helper.getBlockState(target).is(Blocks.STONE)) problems.add("1st pulse placed " + helper.getBlockState(target));
            if (be.getItem(2).getCount() != 1) problems.add("stone left " + be.getItem(2).getCount());
            if (!be.getItem(1).is(Items.STICK)) problems.add("the stick was used");
        });
        off.accept(16);
        on.accept(25);                                      // space taken: nothing happens
        helper.runAfterDelay(35, () -> {
            if (be.getItem(2).getCount() != 1) problems.add("placed into a taken space");
        });
        off.accept(36);
        helper.runAfterDelay(40, () -> helper.setBlock(target, Blocks.AIR));
        on.accept(45);
        off.accept(55);
        helper.runAfterDelay(60, () -> helper.setBlock(target, Blocks.AIR));
        on.accept(65);                                      // stone used up: the log, laid along the Placer's axis
        helper.runAfterDelay(75, () -> {
            var st = helper.getBlockState(target);
            if (!st.is(Blocks.OAK_LOG)) problems.add("4th pulse placed " + st + " (expected the log)");
            else if (st.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) != Direction.Axis.X) problems.add("log not along the Placer's axis: " + st);
            if (!be.getItem(2).isEmpty() || !be.getItem(3).isEmpty()) problems.add("slots after: " + be.getItem(2) + ", " + be.getItem(3));
            if (problems.isEmpty()) helper.succeed(); else helper.fail(String.join("; ", problems));
        });
    }

    /** A piston pushes the Placer with its items inside, and nothing spills out. */
    @GameTest(template = EMPTY)
    public static void placerMovesWithItsItems(GameTestHelper helper) {
        BlockPos placer = new BlockPos(2, 1, 2);
        for (int x = 0; x <= 4; x++) helper.setBlock(x, 1, 2, Blocks.AIR);
        helper.setBlock(1, 1, 2, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(placer, placerFacing(Direction.UP));
        if (helper.getBlockEntity(placer) instanceof com.ideomancer.ideomod.block.PlacerBlockEntity be) {
            be.setItem(0, new ItemStack(Items.COBBLESTONE, 5));
            be.setItem(8, new ItemStack(Items.GLASS, 7));
        }
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            BlockPos moved = new BlockPos(3, 1, 2);
            if (!helper.getBlockState(moved).is(ModBlocks.PLACER.get())) { helper.fail("Placer not pushed", moved); return; }
            if (!(helper.getBlockEntity(moved) instanceof com.ideomancer.ideomod.block.PlacerBlockEntity be)) { helper.fail("no block entity after the move", moved); return; }
            if (be.getItem(0).getCount() != 5 || be.getItem(8).getCount() != 7) { helper.fail("items after the move: " + be.getItem(0) + ", " + be.getItem(8), moved); return; }
            var box = new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
            int spilled = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).size();
            if (spilled > 0) { helper.fail(spilled + " item(s) spilled during the move"); return; }
            helper.succeed();
        });
    }

    // ==================== Server config sent to clients (fixed 2026-10-25) ====================

    /**
     * The server's config, sent as ConfigSyncPacket (through its real encode/decode), replaces
     * the client's values while connected, and leaving the server brings back the client's own
     * file. Own batch: it changes the global sympathetic radius for a moment.
     */
    @GameTest(template = EMPTY, batch = "config")
    public static void clientUsesServerConfigUntilItLeaves(GameTestHelper helper) {
        int own = IdeomodConfig.getSympatheticRadius();
        int sent = own == 7 ? 8 : 7;
        String json = IdeomodConfig.toNetworkString();
        String key = "\"sympathetic_radius\":" + own;
        if (!json.contains(key)) { helper.fail("config JSON has no " + key + ": " + json.substring(0, Math.min(200, json.length()))); return; }
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.ideomancer.ideomod.network.ConfigSyncPacket.encode(
                new com.ideomancer.ideomod.network.ConfigSyncPacket(json.replace(key, "\"sympathetic_radius\":" + sent)), buf);
        com.ideomancer.ideomod.network.ConfigSyncPacket received = com.ideomancer.ideomod.network.ConfigSyncPacket.decode(buf);

        String sentJson;
        try {
            java.lang.reflect.Field f = com.ideomancer.ideomod.network.ConfigSyncPacket.class.getDeclaredField("json");
            f.setAccessible(true);
            sentJson = (String) f.get(received);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        IdeomodConfig.applyServerConfig(sentJson);
        int during = IdeomodConfig.getSympatheticRadius();
        boolean flagged = IdeomodConfig.isUsingServerConfig();
        int pushDuring = IdeomodConfig.getBasePushLimit();
        IdeomodConfig.restoreLocalConfig();
        int after = IdeomodConfig.getSympatheticRadius();

        if (during != sent) helper.fail("client kept radius " + during + " instead of the server's " + sent);
        else if (!flagged) helper.fail("client not marked as using the server's config");
        else if (pushDuring != CONFIGURED_PUSH_LIMIT) helper.fail("other values changed in transit: push limit " + pushDuring);
        else if (after != own || IdeomodConfig.isUsingServerConfig()) helper.fail("after leaving, radius " + after + ", expected its own " + own);
        else helper.succeed();
    }

    // ==================== Fluid Pipe: broken, it leaves its fluid behind (2026-11-26) ====================

    /**
     * A full Fluid Pipe asked for its drops gives an EMPTY Fluid Pipe (its item carries an empty
     * bucket; until 2026-11-26 it carried the full one and placed back full). Placed again (load
     * the drop's BlockEntityTag, then setPlacedBy, as a BlockItem does) it is an empty Fluid
     * Pipe. Two things still make a full pipe: a Fluid Pipe item from before the change, which
     * carries a full bucket, and a Machine Base given a full bucket.
     */
    @GameTest(template = EMPTY)
    public static void fullFluidPipeDropsEmptyAndFullBucketsStillMakeFullPipes(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.MACHINE_FLUID_PIPE.get());
        BlockPos abs = helper.absolutePos(pos);
        if (!(helper.getBlockEntity(pos) instanceof MachineFluidPipeBlockEntity pipe)) { helper.fail("no pipe", pos); return; }
        pipe.setFluidType(FluidType.WATER);
        ItemStack olderItem = com.ideomancer.ideomod.block.machine.MachineSwapHelper.createDrop(ModBlocks.MACHINE_FLUID_PIPE.get(), pipe);
        java.util.List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
                helper.getBlockState(pos), helper.getLevel(), abs, pipe);
        if (drops.size() != 1 || !drops.get(0).is(ModBlocks.MACHINE_FLUID_PIPE.get().asItem())) {
            helper.fail("full pipe dropped " + drops, pos); return;
        }
        String carriedByDrop = String.valueOf(drops.get(0).getTagElement("BlockEntityTag"));
        if (!carriedByDrop.contains("\"minecraft:bucket\"")) { helper.fail("the full pipe's drop carries " + carriedByDrop + ", expected an empty bucket", pos); return; }
        if (pipe.getFluidType() != FluidType.WATER) { helper.fail("asking for its drops emptied the standing pipe", pos); return; }

        BlockPos[] at = {pos, new BlockPos(2, 1, 4)};
        ItemStack[] placedFrom = {drops.get(0), olderItem};
        for (int i = 0; i < 2; i++) {
            helper.setBlock(at[i], Blocks.AIR);
            helper.setBlock(at[i], ModBlocks.MACHINE_FLUID_PIPE.get());
            BlockEntity placed = helper.getBlockEntity(at[i]);
            // as a BlockItem does on placing: merge the data the item carries into the new block entity
            if (placed != null) net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(helper.getLevel(), null, helper.absolutePos(at[i]), placedFrom[i]);
            helper.getBlockState(at[i]).getBlock().setPlacedBy(helper.getLevel(), helper.absolutePos(at[i]), helper.getBlockState(at[i]), null, placedFrom[i]);
        }

        BlockPos frame = new BlockPos(4, 1, 2);
        helper.setBlock(frame, ModBlocks.MACHINE_BLOCK.get());
        if (helper.getBlockEntity(frame) instanceof MachineFrameBlockEntity frameBE) frameBE.setItem(0, new ItemStack(Items.LAVA_BUCKET));

        // Checked at once: a full pipe pours its fluid out (into the next pipe, or the world) on
        // its next tick, which is right but would hide whether it was placed full.
        FluidType[] expected = {FluidType.EMPTY, FluidType.WATER};
        for (int i = 0; i < 2; i++) {
            BlockState st = helper.getBlockState(at[i]);
            String what = i == 0 ? "the pipe placed from the drop" : "the pipe placed from an older full item";
            if (!st.is(ModBlocks.MACHINE_FLUID_PIPE.get())) { helper.fail(what + " became " + st.getBlock(), at[i]); return; }
            if (!(helper.getBlockEntity(at[i]) instanceof MachineFluidPipeBlockEntity p2) || p2.getFluidType() != expected[i]
                    || st.getValue(MachineFluidPipeBlock.FLUID_TYPE) != expected[i]) {
                helper.fail(what + " does not hold " + expected[i], at[i]); return;
            }
        }
        BlockState fs = helper.getBlockState(frame);
        if (!fs.is(ModBlocks.MACHINE_FLUID_PIPE.get()) || fs.getValue(MachineFluidPipeBlock.FLUID_TYPE) != FluidType.LAVA) {
            helper.fail("Machine Base given a lava bucket became " + fs, frame); return;
        }
        for (BlockPos p : at) helper.setBlock(p, Blocks.AIR);
        helper.setBlock(frame, Blocks.AIR);
        helper.succeed();
    }

    /** A full Fluid Pipe in a one-block pit of stone (so what it leaves behind stays put), not due to pass its fluid on. */
    private static MachineFluidPipeBlockEntity fullFluidPipe(GameTestHelper helper, BlockPos pos, FluidType fluid, boolean pit) {
        if (pit) {
            helper.setBlock(pos.below(), Blocks.STONE);
            for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(pos.relative(side), Blocks.STONE);
        }
        helper.setBlock(pos, ModBlocks.MACHINE_FLUID_PIPE.get());
        MachineFluidPipeBlockEntity pipe = (MachineFluidPipeBlockEntity) helper.getBlockEntity(pos);
        pipe.setFluidType(fluid);
        pipe.setTransferCooldown(200);
        return pipe;
    }

    /** Null if a source block of the fluid stands at the position, else what stands there. */
    private static String sourceProblem(GameTestHelper helper, BlockPos pos, FluidType fluid) {
        net.minecraft.world.level.material.FluidState there = helper.getBlockState(pos).getFluidState();
        boolean right = there.isSource() && there.is(fluid == FluidType.WATER
                ? net.minecraft.world.level.material.Fluids.WATER : net.minecraft.world.level.material.Fluids.LAVA);
        return right ? null : "where the pipe stood there is " + helper.getBlockState(pos) + ", expected a " + fluid + " source";
    }

    /** Null if the drops are one empty Fluid Pipe and nothing else (no bucket of any kind beside it), else what is wrong. */
    private static String emptyPipeDropProblem(List<String> drops) {
        if (drops.size() != 1 || !drops.get(0).startsWith("ideomod:machine_fluid_pipe x1 ")) return "it dropped " + drops + ", expected one Fluid Pipe";
        return drops.get(0).contains("\"minecraft:bucket\"") ? null : "its drop carries " + drops.get(0) + ", expected an empty bucket";
    }

    /**
     * A full Fluid Pipe broken by a player: its fluid is left where it stood, as a source block,
     * and nothing is duplicated. In survival one empty Fluid Pipe drops (its item carries an
     * empty bucket, no full one, and no bucket drops beside it); in creative nothing drops.
     */
    private static void brokenFullFluidPipeLeavesItsFluid(GameTestHelper helper, FluidType fluid, net.minecraft.world.level.GameType mode) {
        BlockPos pos = new BlockPos(2, 2, 2);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        fullFluidPipe(helper, pos, fluid, true);
        net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(mode);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        player.gameMode.destroyBlock(helper.absolutePos(pos));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // The drops are read at once: lava left behind burns an item lying in it.
        List<String> drops = dropsNear(helper, pos, true);
        if (helper.getBlockState(pos).is(ModBlocks.MACHINE_FLUID_PIPE.get())) { helper.fail("the pipe was not broken", pos); return; }
        String dropProblem = mode == net.minecraft.world.level.GameType.CREATIVE
                ? (drops.isEmpty() ? null : "broken in creative it dropped " + drops) : emptyPipeDropProblem(drops);
        if (dropProblem != null) { helper.fail(dropProblem, pos); return; }

        helper.runAfterDelay(2, () -> {
            String problem = sourceProblem(helper, pos, fluid);
            List<String> later = dropsNear(helper, pos, true);
            helper.setBlock(pos, Blocks.AIR);
            if (problem != null) { helper.fail(problem, pos); return; }
            if (!later.isEmpty()) { helper.fail("something more dropped afterwards: " + later, pos); return; }
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void brokenFullFluidPipeLeavesWaterAndDropsEmpty(GameTestHelper helper) {
        brokenFullFluidPipeLeavesItsFluid(helper, FluidType.WATER, net.minecraft.world.level.GameType.SURVIVAL);
    }

    @GameTest(template = EMPTY)
    public static void brokenFullFluidPipeLeavesLavaAndDropsEmpty(GameTestHelper helper) {
        brokenFullFluidPipeLeavesItsFluid(helper, FluidType.LAVA, net.minecraft.world.level.GameType.SURVIVAL);
    }

    @GameTest(template = EMPTY)
    public static void fullFluidPipeBrokenInCreativeLeavesItsWater(GameTestHelper helper) {
        brokenFullFluidPipeLeavesItsFluid(helper, FluidType.WATER, net.minecraft.world.level.GameType.CREATIVE);
    }

    /** Blown up (drops are asked for before the block goes, the other order from a player's break): the same, once. */
    @GameTest(template = EMPTY)
    public static void explodedFullFluidPipeLeavesWaterAndDropsEmpty(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        fullFluidPipe(helper, pos, FluidType.WATER, true);
        explodeAt(helper, helper.absolutePos(pos));
        String dropProblem = emptyPipeDropProblem(dropsNear(helper, pos, true));
        if (dropProblem != null) { helper.fail("blown up, " + dropProblem, pos); return; }
        helper.runAfterDelay(2, () -> {
            String problem = sourceProblem(helper, pos, FluidType.WATER);
            List<String> later = dropsNear(helper, pos, true);
            helper.setBlock(pos, Blocks.AIR);
            if (problem != null) { helper.fail(problem, pos); return; }
            if (!later.isEmpty()) { helper.fail("something more dropped afterwards: " + later, pos); return; }
            helper.succeed();
        });
    }

    /**
     * An empty Fluid Pipe broken leaves nothing; and a full one turned back into a Machine Base by
     * taking the bucket out of its slot leaves nothing either: the bucket taken out is the full
     * one, so the fluid went with it.
     */
    @GameTest(template = EMPTY)
    public static void emptyOrUnfittedFluidPipeLeavesNothingBehind(GameTestHelper helper) {
        BlockPos broken = new BlockPos(1, 2, 2), unfitted = new BlockPos(3, 2, 2);
        fullFluidPipe(helper, broken, FluidType.EMPTY, false);
        helper.getLevel().destroyBlock(helper.absolutePos(broken), true);
        MachineFluidPipeBlockEntity full = fullFluidPipe(helper, unfitted, FluidType.LAVA, false);
        ItemStack taken = full.removeItem(0, 1);
        if (!taken.is(Items.LAVA_BUCKET)) { helper.fail("the item taken out of a full lava pipe's slot is " + taken, unfitted); return; }
        if (!helper.getBlockState(unfitted).is(ModBlocks.MACHINE_BLOCK.get())) {
            helper.fail("with its bucket taken out the pipe became " + helper.getBlockState(unfitted).getBlock(), unfitted); return;
        }
        helper.runAfterDelay(3, () -> {
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 1, 1), new BlockPos(4, 3, 3))) {
                if (!helper.getBlockState(p).getFluidState().isEmpty()) { helper.fail("fluid was left behind: " + helper.getBlockState(p), p.immutable()); return; }
            }
            if (!helper.getBlockState(broken).isAir()) { helper.fail("the broken empty pipe left " + helper.getBlockState(broken), broken); return; }
            helper.succeed();
        });
    }

    /** A full Fluid Pipe moved by a piston carries its fluid: it arrives full, and no fluid and no item is left anywhere. */
    @GameTest(template = EMPTY)
    public static void pistonMovedFullFluidPipeKeepsItsFluidAndLeavesNoneBehind(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 2), to = new BlockPos(3, 2, 2);
        fullFluidPipe(helper, from, FluidType.WATER, false);
        helper.setBlock(new BlockPos(1, 2, 2), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(new BlockPos(0, 2, 2), Blocks.REDSTONE_BLOCK);
        boolean[] wentOut = {false};
        helper.runAfterDelay(8, () -> {
            wentOut[0] = helper.getLevel().getBlockEntity(helper.absolutePos(to)) instanceof MachineFluidPipeBlockEntity pipe
                    && pipe.getFluidType() == FluidType.WATER;
            helper.setBlock(new BlockPos(0, 2, 2), Blocks.AIR);
        });
        helper.runAfterDelay(18, () -> {
            if (!wentOut[0]) { helper.fail("pushed, the pipe did not arrive full of water", to); return; }
            if (!(helper.getLevel().getBlockEntity(helper.absolutePos(from)) instanceof MachineFluidPipeBlockEntity pipe)
                    || pipe.getFluidType() != FluidType.WATER
                    || helper.getBlockState(from).getValue(MachineFluidPipeBlock.FLUID_TYPE) != FluidType.WATER) {
                helper.fail("pulled back, the pipe is not there full of water: " + helper.getBlockState(from), from); return;
            }
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 1, 1), new BlockPos(4, 3, 3))) {
                if (!helper.getBlockState(p).getFluidState().isEmpty()) { helper.fail("the moved pipe left fluid behind: " + helper.getBlockState(p), p.immutable()); return; }
            }
            List<String> drops = dropsNear(helper, from, true);
            if (!drops.isEmpty()) { helper.fail("the moved pipe dropped " + drops, from); return; }
            helper.succeed();
        });
    }

    /**
     * A full Fluid Pipe destroyed while a piston moves it: one empty Fluid Pipe drops and its
     * water is left where the moving block was. Nothing is lost and nothing is doubled.
     */
    @GameTest(template = EMPTY)
    public static void destroyedMovingFullFluidPipeLeavesItsWater(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        int[] sinceHit = {-1};
        for (int y = 0; y <= 4; y++) helper.setBlock(2, y, 3, Blocks.AIR);
        fullFluidPipe(helper, from, FluidType.WATER, false);
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        helper.onEachTick(() -> {
            BlockPos abs = helper.absolutePos(to);
            if (sinceHit[0] < 0) {
                if (!(level.getBlockEntity(abs) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity)) return;
                sinceHit[0] = 0;
                level.destroyBlock(abs, true);
                return;
            }
            if (++sinceHit[0] != 2) return;
            // looked at two ticks on, before the water starts to run
            String problem = sourceProblem(helper, to, FluidType.WATER);
            String dropProblem = emptyPipeDropProblem(dropsNear(helper, to, true));
            helper.setBlock(to, Blocks.AIR);
            if (problem != null) { helper.fail("destroyed mid-move: " + problem, to); return; }
            if (dropProblem != null) { helper.fail("destroyed mid-move, " + dropProblem, to); return; }
            helper.succeed();
        });
    }

    // ==================== Machine Pipe and Storage: broken, they spill what they hold (2026-11-26) ====================

    /**
     * A Machine Pipe broken by a player drops the item it was passing on beside itself, and its
     * own item carries only its hopper; a Machine Storage does the same with its nine slots and
     * its barrel. (Moved by a piston both keep what they hold: the "arriving" Pipe tests and
     * storageMovesWithItsContents.)
     */
    @GameTest(template = EMPTY)
    public static void brokenPipeAndStorageSpillWhatTheyHoldAndDropWithOnlyTheirSlotItem(GameTestHelper helper) {
        BlockPos pipePos = new BlockPos(1, 1, 1), storagePos = new BlockPos(1, 1, 7);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        helper.setBlock(pipePos, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(pipePos)).setItem(0, new ItemStack(Items.HOPPER));
        ((com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(pipePos)).setTransitItem(new ItemStack(Items.IRON_INGOT, 5));
        placeStorage(helper, storagePos, 7);

        net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        BlockPos[] at = {pipePos, storagePos};
        String[][] expected = {{"ideomod:machine_pipe x1 ", "minecraft:hopper", "minecraft:iron_ingot x5", "iron_ingot"},
                {"ideomod:machine_storage x1 ", "minecraft:barrel", "minecraft:cobblestone x7", "cobblestone"}};
        for (int i = 0; i < 2; i++) {
            player.gameMode.destroyBlock(helper.absolutePos(at[i]));
            List<String> drops = dropsNear(helper, at[i], true);
            String[] want = expected[i];
            String own = drops.stream().filter(line -> line.startsWith(want[0])).findFirst().orElse(null);
            if (drops.size() != 2 || own == null || !own.contains(want[1]) || own.contains(want[3]) || !drops.contains(want[2])) {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                helper.fail("broken, it dropped " + drops + "; expected its own item carrying only " + want[1] + ", and " + want[2] + " beside it", at[i]);
                return;
            }
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.succeed();
    }

    /**
     * A powered empty Fluid Pipe takes a real water source beside it, but leaves a waterlogged block
     * alone (it used to take the water by deleting the whole slab, frame or chest).
     */
    @GameTest(template = EMPTY)
    public static void fluidPipeLeavesWaterloggedBlocksAlone(GameTestHelper helper) {
        BlockPos pipePos = new BlockPos(2, 2, 2), slab = new BlockPos(3, 2, 2);
        helper.setBlock(pipePos, ModBlocks.MACHINE_FLUID_PIPE.get());
        helper.setBlock(slab, Blocks.OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.WATERLOGGED, true));
        helper.setBlock(2, 3, 2, Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(20, () -> {
            if (!helper.getBlockState(slab).is(Blocks.OAK_SLAB)) { helper.fail("the waterlogged slab was taken: " + helper.getBlockState(slab), slab); return; }
            if (helper.getBlockEntity(pipePos) instanceof MachineFluidPipeBlockEntity p && p.getFluidType() != FluidType.EMPTY) {
                helper.fail("the pipe took water out of a waterlogged block", pipePos); return;
            }
            // and a real source still works
            helper.setBlock(1, 2, 2, Blocks.WATER);
            helper.runAfterDelay(20, () -> {
                if (helper.getBlockEntity(pipePos) instanceof MachineFluidPipeBlockEntity p && p.getFluidType() == FluidType.WATER
                        && !helper.getBlockState(new BlockPos(1, 2, 2)).is(Blocks.WATER)) helper.succeed();
                else helper.fail("the pipe did not take a real water source", pipePos);
            });
        });
    }

    /** Stepping on a framed redstone ore leaves it framed (the ore used to replace the whole block with itself). */
    @GameTest(template = EMPTY)
    public static void steppingOnFramedRedstoneOreKeepsTheFrame(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.IRON_FRAMED_BLOCK.get());
        if (!(helper.getBlockEntity(pos) instanceof com.ideomancer.ideomod.block.frame.FramedBlockEntity fbe)) { helper.fail("no framed block entity", pos); return; }
        net.minecraft.nbt.CompoundTag tag = fbe.saveWithoutMetadata();
        tag.putString("InnerBlock", "minecraft:redstone_ore");
        fbe.load(tag);
        net.minecraft.world.entity.Entity pig = helper.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(2, 2, 2));
        BlockState state = helper.getBlockState(pos);
        state.getBlock().stepOn(helper.getLevel(), helper.absolutePos(pos), state, pig);
        helper.runAfterDelay(2, () -> {
            if (helper.getBlockState(pos).is(ModBlocks.IRON_FRAMED_BLOCK.get())) helper.succeed();
            else helper.fail("stepping on it turned the framed redstone ore into " + helper.getBlockState(pos), pos);
        });
    }

    /** A framed-block item with a malformed inner id (only via commands) has a name and no inner block, instead of throwing. */
    @GameTest(template = EMPTY)
    public static void malformedInnerBlockIdIsTreatedAsEmpty(GameTestHelper helper) {
        ItemStack stack = new ItemStack(ModBlocks.IRON_FRAMED_BLOCK.get());
        net.minecraft.nbt.CompoundTag be = new net.minecraft.nbt.CompoundTag();
        be.putString("InnerBlock", "Bad Id");
        stack.getOrCreateTag().put("BlockEntityTag", be);
        try {
            if (com.ideomancer.ideomod.block.frame.FramedBlockEntity.getInnerBlockIdFromStack(stack) != null) { helper.fail("a malformed id was read as a block"); return; }
            stack.getHoverName();
            BlockPos pos = new BlockPos(2, 1, 2);
            helper.setBlock(pos, ModBlocks.IRON_FRAMED_BLOCK.get());
            helper.getBlockEntity(pos).load(be);
            helper.succeed();
        } catch (RuntimeException e) {
            helper.fail("a malformed inner id threw: " + e);
        }
    }

    /**
     * A filled Hollowstone broken by a survival player (vanilla's own break path):
     * a pickaxe drops shards and leaves the inner block standing; a Silk Touch pickaxe drops the
     * filled Hollowstone and leaves nothing; a Silk Touch shovel (can't harvest it) drops nothing
     * but still leaves the inner block standing.
     */
    @GameTest(template = EMPTY)
    public static void minedFilledHollowstoneDropsAndLeavesItsInnerBlock(GameTestHelper helper) {
        ItemStack silkPick = new ItemStack(Items.DIAMOND_PICKAXE);
        silkPick.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, 1);
        ItemStack silkShovel = new ItemStack(Items.DIAMOND_SHOVEL);
        silkShovel.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, 1);
        ItemStack[] tools = {new ItemStack(Items.DIAMOND_PICKAXE), silkPick, silkShovel};
        BlockPos[] at = {new BlockPos(1, 1, 1), new BlockPos(3, 1, 1), new BlockPos(5, 1, 1)};
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        net.minecraftforge.common.util.FakePlayer fp = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        fp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        String[] result = new String[3];
        for (int i = 0; i < 3; i++) {
            helper.setBlock(at[i], ModBlocks.HOLLOW_STONE.get().defaultBlockState().setValue(HollowstoneBlock.FILLED, true));
            if (helper.getBlockEntity(at[i]) instanceof com.ideomancer.ideomod.block.HollowstoneBlockEntity h) {
                h.setInnerBlock(new ResourceLocation("minecraft:obsidian"));
            }
            BlockPos abs = helper.absolutePos(at[i]);
            fp.setItemInHand(InteractionHand.MAIN_HAND, tools[i].copy());
            fp.gameMode.destroyBlock(abs);
            List<net.minecraft.world.entity.item.ItemEntity> items = level.getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(abs).inflate(1.5));
            int shards = 0, hollowstone = 0;
            for (var e : items) {
                if (e.getItem().is(ModItems.HOLLOW_STONE_SHARD.get())) shards += e.getItem().getCount();
                if (e.getItem().is(ModItems.HOLLOW_STONE.get())) hollowstone += e.getItem().getCount();
                e.discard();
            }
            result[i] = level.getBlockState(abs).getBlock() + " shards=" + shards + " hollowstone=" + hollowstone;
            boolean ok = switch (i) {
                case 0 -> level.getBlockState(abs).is(Blocks.OBSIDIAN) && shards >= 5 && shards <= 9 && hollowstone == 0;
                case 1 -> level.getBlockState(abs).isAir() && shards == 0 && hollowstone == 1;
                default -> level.getBlockState(abs).is(Blocks.OBSIDIAN) && shards == 0 && hollowstone == 0;
            };
            if (!ok) { helper.fail(new String[]{"pickaxe", "Silk Touch pickaxe", "Silk Touch shovel"}[i] + ": " + result[i], at[i]); return; }
        }
        helper.succeed();
    }

    /**
     * A hopper under a Machine Drill leaves its pickaxe alone (it used to pull it out, turning the
     * Drill back into a Base), and a hopper pointing into an empty Machine Base still feeds it.
     */
    @GameTest(template = EMPTY)
    public static void hoppersFeedMachinesButNeverTakeTheirItem(GameTestHelper helper) {
        BlockPos drill = new BlockPos(1, 2, 1);
        helper.setBlock(1, 1, 1, Blocks.HOPPER);
        helper.setBlock(drill, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(drill)).setItem(0, new ItemStack(Items.IRON_PICKAXE));
        BlockPos base = new BlockPos(4, 1, 1);
        helper.setBlock(base, ModBlocks.MACHINE_BLOCK.get());
        helper.setBlock(4, 2, 1, Blocks.HOPPER);   // a hopper above points down into the Base
        if (helper.getBlockEntity(new BlockPos(4, 2, 1)) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
            hopper.setItem(0, new ItemStack(Items.REPEATER));
        }
        helper.runAfterDelay(30, () -> {
            if (!helper.getBlockState(drill).is(ModBlocks.MACHINE_DRILL.get())) { helper.fail("the hopper took the Drill's pickaxe: " + helper.getBlockState(drill), drill); return; }
            if (!helper.getBlockState(base).is(ModBlocks.MACHINE_REPEATER.get())) { helper.fail("a hopper no longer feeds an empty Machine Base: " + helper.getBlockState(base), base); return; }
            helper.succeed();
        });
    }

    /**
     * Taking the Oddstone out of a powered source Transmitter (as the GUI does) switches its
     * channel's receivers off; they used to stay on.
     */
    @GameTest(template = EMPTY)
    public static void takingTheChannelOutOfASourceTransmitterTurnsReceiversOff(GameTestHelper helper) {
        BlockPos source = new BlockPos(1, 1, 2), receiver = new BlockPos(4, 1, 2), lamp = new BlockPos(5, 1, 2);
        helper.setBlock(source, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(source)).setItem(0, new ItemStack(ModBlocks.ODDSTONE.get()));
        helper.setBlock(receiver, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(receiver)).setItem(0, new ItemStack(ModBlocks.ODDSTONE.get()));
        helper.setBlock(lamp, Blocks.REDSTONE_LAMP);
        helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(10, () -> {
            if (!helper.getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT)) { helper.fail("the receiver never came on", lamp); return; }
            ((net.minecraft.world.Container) helper.getBlockEntity(source)).removeItem(0, 1);
            helper.runAfterDelay(10, () -> {
                if (helper.getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT)) helper.fail("the receiver stayed on after the source lost its channel", lamp);
                else helper.succeed();
            });
        });
    }

    /**
     * Shift-clicking a stack of barrels into a Machine Base's menu (vanilla's own quick-move loop)
     * puts one barrel in, making a Storage, and stops: the rest of the stack used to pour into the
     * new Storage's slots.
     */
    @GameTest(template = EMPTY)
    public static void shiftClickingAStackIntoABaseMovesOnlyOne(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        net.minecraftforge.common.util.FakePlayer fp = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        fp.getInventory().clearContent();
        fp.getInventory().setItem(0, new ItemStack(Items.BARREL, 64));
        var menu = new com.ideomancer.ideomod.block.machine.MachineFrameMenu(1, fp.getInventory(), helper.absolutePos(pos));
        int index = -1;
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);
            if (slot.container == fp.getInventory() && slot.getContainerSlot() == 0) { index = i; break; }
        }
        if (index < 0) { helper.fail("no hotbar slot in the menu"); return; }
        menu.clicked(index, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, fp);
        int left = fp.getInventory().getItem(0).getCount();
        fp.getInventory().clearContent();
        if (!helper.getBlockState(pos).is(ModBlocks.MACHINE_STORAGE.get())) { helper.fail("the barrel didn't make a Storage: " + helper.getBlockState(pos), pos); return; }
        var storage = (com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity) helper.getBlockEntity(pos);
        int stored = storage.countItem(Items.BARREL) - 1;   // minus the one in the machine slot
        if (left == 63 && stored == 0) helper.succeed();
        else helper.fail("shift-click left " + left + " barrels in hand and put " + stored + " in the Storage's slots");
    }

    /**
     * A Machine Sticky Piston, like a vanilla one, can't pull Oddstone directly: pushed out, the
     * Cobbled Oddstone stays when the piston retracts, while stone in the same setup comes back.
     */
    @GameTest(template = EMPTY)
    public static void machineStickyPistonDoesNotPullOddstone(GameTestHelper helper) {
        Block[] blocks = {ModBlocks.COBBLED_ODDSTONE.get(), Blocks.STONE};
        for (int i = 0; i < 2; i++) {
            int z = 1 + 3 * i;
            helper.setBlock(new BlockPos(1, 1, z), ModBlocks.MACHINE_BLOCK.get());
            ((MachineFrameBlockEntity) helper.getBlockEntity(new BlockPos(1, 1, z))).setItem(0, new ItemStack(Items.STICKY_PISTON));
            helper.setBlock(new BlockPos(2, 1, z), blocks[i]);
        }
        helper.runAfterDelay(2, () -> { helper.setBlock(0, 1, 1, Blocks.REDSTONE_BLOCK); helper.setBlock(0, 1, 4, Blocks.REDSTONE_BLOCK); });
        helper.runAfterDelay(12, () -> {
            if (!helper.getBlockState(new BlockPos(3, 1, 1)).is(blocks[0]) || !helper.getBlockState(new BlockPos(3, 1, 4)).is(blocks[1])) {
                helper.fail("the Machine Sticky Pistons did not push"); return;
            }
            helper.setBlock(0, 1, 1, Blocks.AIR);
            helper.setBlock(0, 1, 4, Blocks.AIR);
        });
        helper.runAfterDelay(24, () -> {
            if (!helper.getBlockState(new BlockPos(3, 1, 1)).is(blocks[0])) helper.fail("the Machine Sticky Piston pulled Oddstone back", new BlockPos(2, 1, 1));
            else if (!helper.getBlockState(new BlockPos(2, 1, 4)).is(Blocks.STONE)) helper.fail("the Machine Sticky Piston no longer pulls stone", new BlockPos(2, 1, 4));
            else helper.succeed();
        });
    }

    // ==================== Track and Trolley (pulses, 2026-11-18) ====================
    // In their own batch: the 40-Track column reaches far above its own test.

    private static void trackLine(GameTestHelper helper, int x0, int x1, int y, int z) {
        for (int x = x0; x <= x1; x++) helper.setBlock(x, y, z, ModBlocks.MACHINE_TRACK.get());
    }

    private static int trackPower(GameTestHelper helper, int x, int y, int z) {
        BlockState s = helper.getBlockState(new BlockPos(x, y, z));
        return s.is(ModBlocks.MACHINE_TRACK.get()) ? s.getValue(com.ideomancer.ideomod.block.machine.MachineTrackBlock.POWER) : -1;
    }

    /**
     * There is no limit to a line: a pulse started at the bottom of a column of 40 Tracks reaches the
     * top and pushes the Trolley beside it up one block (a signal that faded by 1 per Track stopped
     * after 15).
     */
    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "tracks")
    public static void trackPulseHasNoLengthLimit(GameTestHelper helper) {
        for (int y = 2; y <= 41; y++) helper.setBlock(2, y, 2, ModBlocks.MACHINE_TRACK.get());
        helper.setBlock(3, 41, 2, ModBlocks.MACHINE_TROLLEY.get());
        helper.setBlock(3, 42, 2, Blocks.AIR);  // above the test area the test world is solid rock
        helper.runAfterDelay(2, () -> helper.setBlock(2, 1, 2, Blocks.REDSTONE_BLOCK));
helper.runAfterDelay(60, () -> {
            if (helper.getBlockState(new BlockPos(3, 42, 2)).is(ModBlocks.MACHINE_TROLLEY.get())
                    && !helper.getBlockState(new BlockPos(3, 41, 2)).is(ModBlocks.MACHINE_TROLLEY.get())) helper.succeed();
            else helper.fail("the pulse did not push the Trolley beside the 40th Track up", new BlockPos(3, 41, 2));
        });
    }

    /**
     * A Track pushes away from the side the pulse came from, one block per pulse: powered from the
     * west end the Trolley goes one block east; then from the east end, one block back west.
     */
    @GameTest(template = EMPTY, timeoutTicks = 120, batch = "tracks")
    public static void trackPushesAwayFromWhereThePulseCame(GameTestHelper helper) {
        trackLine(helper, 1, 6, 1, 2);
        helper.setBlock(3, 2, 2, ModBlocks.MACHINE_TROLLEY.get());
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(20, () -> {
            if (!helper.getBlockState(new BlockPos(4, 2, 2)).is(ModBlocks.MACHINE_TROLLEY.get())) {
                helper.fail("a pulse from the west end did not move the Trolley exactly one block east", new BlockPos(4, 2, 2));
                return;
            }
            helper.setBlock(0, 1, 2, Blocks.AIR);
            helper.setBlock(7, 1, 2, Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(40, () -> {
            if (helper.getBlockState(new BlockPos(3, 2, 2)).is(ModBlocks.MACHINE_TROLLEY.get())) helper.succeed();
            else helper.fail("a pulse from the east end did not move the Trolley one block back west", new BlockPos(3, 2, 2));
        });
    }

    /** A Track never stays on: a signal held on gives one pulse, and the line goes dark behind it. */
    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "tracks")
    public static void trackHeldSignalIsOnePulse(GameTestHelper helper) {
        trackLine(helper, 1, 6, 1, 2);
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(4, () -> {
            if (trackPower(helper, 1, 1, 2) <= 0 && trackPower(helper, 2, 1, 2) <= 0) helper.fail("no pulse went down the line");
        });
        helper.runAfterDelay(30, () -> {
            for (int x = 1; x <= 6; x++) {
                if (trackPower(helper, x, 1, 2) != 0) { helper.fail("Track " + x + " stayed lit while the signal was held", new BlockPos(x, 1, 2)); return; }
            }
            helper.succeed();
        });
    }

    /**
     * A pulse can't run round a closed ring of Tracks forever: each Track passes a pulse on once,
     * so the ring is dark again soon after.
     */
    @GameTest(template = EMPTY, timeoutTicks = 120, batch = "tracks")
    public static void trackPulseDiesInALoop(GameTestHelper helper) {
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                if (x == 1 || x == 5 || z == 1 || z == 5) helper.setBlock(x, 1, z, ModBlocks.MACHINE_TRACK.get());
            }
        }
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 1, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(6, () -> {
            boolean lit = false;
            for (int x = 1; x <= 5; x++) lit |= trackPower(helper, x, 1, 1) > 0 || trackPower(helper, x, 1, 5) > 0;
            if (!lit) helper.fail("no pulse went round the ring");
        });
        int[] ticks = {0};
        helper.onEachTick(() -> {
            if (++ticks[0] < 40) return;
            for (int x = 1; x <= 5; x++) {
                for (int z = 1; z <= 5; z++) {
                    if ((x == 1 || x == 5 || z == 1 || z == 5) && trackPower(helper, x, 1, z) != 0) {
                        helper.fail("the pulse was still going round the ring at Track " + x + "," + z, new BlockPos(x, 1, z));
                        return;
                    }
                }
            }
            if (ticks[0] >= 60) helper.succeed();
        });
    }

    /** Each rising edge is its own pulse: three pulses move a Trolley three blocks. */
    @GameTest(template = EMPTY, timeoutTicks = 160, batch = "tracks")
    public static void trackEveryPulseMovesTheTrolleyOnce(GameTestHelper helper) {
        trackLine(helper, 1, 7, 1, 2);
        helper.setBlock(2, 2, 2, ModBlocks.MACHINE_TROLLEY.get());
        for (int i = 0; i < 3; i++) {
            int t = 2 + i * 20;
            helper.runAfterDelay(t, () -> helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
            helper.runAfterDelay(t + 6, () -> helper.setBlock(0, 1, 2, Blocks.AIR));
        }
        helper.runAfterDelay(80, () -> {
            if (helper.getBlockState(new BlockPos(5, 2, 2)).is(ModBlocks.MACHINE_TROLLEY.get())) helper.succeed();
            else helper.fail("three pulses did not move the Trolley exactly three blocks (from x=2 to x=5)", new BlockPos(5, 2, 2));
        });
    }

    // ==================== Circuits, still and moving (2026-11-18) ====================
    // Each circuit is a row of machine blocks at y=2 on a strip of iron frames at y=1 (frames stick to
    // machine blocks but carry no redstone), along x from x=1, at z=2. The first block is a Toggle
    // latched on by a pulse from its west at the start, so the circuit carries its own power source.
    // In the moving version a sticky piston at (0,1,2), facing east, driven 3 ticks on / 3 off, pushes
    // and pulls the whole strip one block for MOVE_TICKS ticks, then rests.
    // Machine blocks may pause while they are moving pistons; between moves they must keep working:
    // no spurious flips, nothing lost, and the same rhythm once still again.

    // MOVE_TICKS is a whole number of piston cycles (6 and 20 ticks), so moving stops fully retracted:
    // a sticky piston that loses power mid-push leaves its block behind (vanilla).
    private static final int SETTLE = 40, OBSERVE = 200, MOVE_TICKS = 240, AFTER = 100;

    private record Part(int x, Item item, java.util.function.Consumer<net.minecraft.world.level.block.entity.BlockEntity> setup) {}

    private static Part part(int x, Item item) { return new Part(x, item, be -> {}); }

    private static Part engine(int x, int interval) {
        return new Part(x, Items.FURNACE, be -> {
            var e = (com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity) be;
            e.setItem(com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity.FUEL_SLOT, new ItemStack(Items.COAL, 64));
            e.setPulseInterval(interval);
        });
    }

    /** "powered" (or Conductor "power" > 0) of whatever machine block is there; null if it is not a settled block. */
    private static Integer outputOf(BlockState s) {
        for (net.minecraft.world.level.block.state.properties.Property<?> p : s.getProperties()) {
            if (p.getName().equals("power")) return (Integer) s.getValue(p);
            if (p.getName().equals("powered")) return ((Boolean) s.getValue(p)) ? 1 : 0;
        }
        return null;
    }

    /** Where the strip is now: 0 at rest, 1 pushed east; -1 while any part is moving (or missing). */
    private static int stripOffset(GameTestHelper h, Part[] parts) {
        for (int off = 0; off <= 1; off++) {
            boolean all = true;
            for (Part p : parts) {
                BlockState s = h.getBlockState(new BlockPos(p.x() + off, 2, 2));
                if (!(s.getBlock() instanceof com.ideomancer.ideomod.block.machine.AbstractMachineBlock)) { all = false; break; }
            }
            if (all) return off;
        }
        return -1;
    }

    /**
     * Builds the circuit, latches the first Toggle on, optionally drives the piston, and calls the check
     * with per-tick output readings: readings.get(tick)[i] = output of part i, or null while moving.
     */
    private static void runCircuit(GameTestHelper h, Part[] parts, int frameTo, boolean moving,
                                   java.util.function.BiFunction<java.util.List<Integer[]>, int[], String> check) {
        runCircuit(h, parts, frameTo, moving ? 3 : 0, check);
    }

    /** halfPeriod: piston driver on for this many ticks, then off as long; 0 = still. */
    private static void runCircuit(GameTestHelper h, Part[] parts, int frameTo, int halfPeriod,
                                   java.util.function.BiFunction<java.util.List<Integer[]>, int[], String> check) {
        runCircuit(h, parts, frameTo, halfPeriod, false, check);
    }

    /**
     * instant: every move is cut short, the moving blocks snapped to where they are going (vanilla's
     * finalTick, the path a fast flying-machine engine's moves take: the blocks are placed as a plain
     * block placement, not a piston landing). Farthest from the piston first.
     */
    private static void runCircuit(GameTestHelper h, Part[] parts, int frameTo, int halfPeriod, boolean instant,
                                   java.util.function.BiFunction<java.util.List<Integer[]>, int[], String> check) {
        runCircuit(h, parts, frameTo, halfPeriod, instant, new int[]{OBSERVE, MOVE_TICKS, AFTER}, null, null, check);
    }

    /**
     * The same with its own timetable and surroundings, for machines that do something to the world
     * round them (the four-way tests further down). times: ticks standing still (after SETTLE), ticks
     * of piston driving (a whole number of piston cycles), ticks afterwards. scenery is built with
     * the circuit; eachTick is called every tick with the tick number and where the strip is (0 at
     * rest, 1 pushed out, -1 in between). With scenery, the whole plot is cleared at the end.
     */
    private static void runCircuit(GameTestHelper h, Part[] parts, int frameTo, int halfPeriod, boolean instant, int[] times,
                                   Runnable scenery, java.util.function.BiConsumer<Integer, Integer> eachTick,
                                   java.util.function.BiFunction<java.util.List<Integer[]>, int[], String> check) {
        final int OBSERVE = times[0], MOVE_TICKS = times[1], AFTER = times[2];
        boolean moving = halfPeriod > 0;
        for (int x = 1; x <= frameTo; x++) h.setBlock(x, 1, 2, ModBlocks.IRON_FRAME.get());
        for (Part p : parts) {
            h.setBlock(p.x(), 2, 2, ModBlocks.MACHINE_BLOCK.get());
            ((MachineFrameBlockEntity) h.getBlockEntity(new BlockPos(p.x(), 2, 2))).setItem(0, new ItemStack(p.item()));
        }
        if (scenery != null) scenery.run();
        h.runAfterDelay(2, () -> { for (Part p : parts) p.setup().accept(h.getBlockEntity(new BlockPos(p.x(), 2, 2))); });
        h.runAfterDelay(5, () -> h.setBlock(0, 2, 2, Blocks.REDSTONE_BLOCK));   // latch the first Toggle on
        h.runAfterDelay(7, () -> h.setBlock(0, 2, 2, Blocks.AIR));
        // the piston only after the latch: the latch block sits right above where it goes
        if (moving) h.runAfterDelay(10, () -> h.setBlock(0, 1, 2, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST)));
        int moveFrom = SETTLE + OBSERVE, moveTo = moveFrom + MOVE_TICKS, end = moveTo + AFTER;
        java.util.List<Integer[]> readings = new java.util.ArrayList<>();
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            if (instant) {
                for (int x = frameTo + 2; x >= 0; x--) {
                    for (int y = 1; y <= 2; y++) {
                        if (h.getBlockEntity(new BlockPos(x, y, 2)) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity m
                                && !m.isSourcePiston()) m.finalTick();
                    }
                }
            }
            if (moving && t >= moveFrom && t < moveTo) {
                boolean on = ((t - moveFrom) / halfPeriod) % 2 == 0;
                h.setBlock(0, 0, 2, on ? Blocks.REDSTONE_BLOCK : Blocks.STONE);
            } else if (moving && t == moveTo) {
                h.setBlock(0, 0, 2, Blocks.STONE);
            }
            if (eachTick != null) eachTick.accept(t, stripOffset(h, parts));
            if (t < SETTLE) return;
            int off = stripOffset(h, parts);
            Integer[] row = new Integer[parts.length];
            if (off >= 0) for (int i = 0; i < parts.length; i++) row[i] = outputOf(h.getBlockState(new BlockPos(parts[i].x() + off, 2, 2)));
            readings.add(row);
            if (t == end) {
                String problem = check.apply(readings, new int[]{OBSERVE, moving ? MOVE_TICKS : 0, AFTER});
                Ideomod.LOGGER.info("[CIRCUIT] ^ {} half={} snapped={}: {}", java.util.Arrays.stream(parts).map(pt -> pt.item().toString()).toList(),
                        halfPeriod, instant, problem == null ? "ok" : problem);
                if (stripOffset(h, parts) != 0) problem = "the circuit did not come back to rest at its start" + (problem == null ? "" : "; " + problem);
                // Take the circuit down: a finished test stays standing, and a clock left running beside
                // the next batch's tests (laid out over the same ground) fed signals into them.
                for (int x = 0; x <= frameTo + 3; x++) for (int y = 0; y <= 2; y++) h.setBlock(x, y, 2, Blocks.AIR);
                if (scenery != null) clearPlot(h);
                if (problem == null) h.succeed(); else h.fail(problem);
            }
        });
    }

    /** Rising edges of part i within readings[from, to) (ticks with no reading are skipped). */
    private static int risesOf(java.util.List<Integer[]> r, int i, int from, int to) {
        int n = 0; Integer last = null;
        for (int k = from; k < to && k < r.size(); k++) {
            Integer v = r.get(k)[i]; if (v == null) continue;
            if (last != null && last == 0 && v > 0) n++;
            last = v;
        }
        return n;
    }

    /** Changes (either way) of part i within readings[from, to). */
    private static int flipsOf(java.util.List<Integer[]> r, int i, int from, int to) {
        int n = 0; Integer last = null;
        for (int k = from; k < to && k < r.size(); k++) {
            Integer v = r.get(k)[i]; if (v == null) continue;
            if (last != null && !last.equals(v)) n++;
            last = v;
        }
        return n;
    }

    /** Gaps in ticks between rising edges of part i within readings[from, to). */
    private static java.util.List<Integer> pulseGaps(java.util.List<Integer[]> r, int i, int from, int to) {
        java.util.List<Integer> gaps = new java.util.ArrayList<>(); Integer last = null; int lastRise = -1;
        for (int k = from; k < to && k < r.size(); k++) {
            Integer v = r.get(k)[i]; if (v == null) { last = null; continue; }
            if (last != null && last == 0 && v > 0) { if (lastRise >= 0) gaps.add(k - lastRise); lastRise = k; }
            last = v;
        }
        return gaps;
    }

    /** Never off where it was read (the latched source Toggle must stay on). */
    private static String staysOn(java.util.List<Integer[]> r, int i, String name) {
        for (int k = 0; k < r.size(); k++) if (r.get(k)[i] != null && r.get(k)[i] == 0) return name + " went off at reading " + k;
        return null;
    }

    /**
     * The shared check for "a clock drives a Toggle": in each phase, the far Toggle flips once per clock
     * pulse; while still, the clock keeps its interval exactly; while moving it may be slowed but must keep
     * going; after moving it is back to its exact interval; the latched source never goes off.
     */
    private static String clockFlipsToggle(java.util.List<Integer[]> r, int[] phases, int clock, int toggle, int interval) {
        return clockFlipsToggle(r, phases, clock, toggle, interval, 2);
    }

    /**
     * minMoveFlips: how many flips the moving phase must show. 0 for the fast piston: there the circuit
     * gets no tick of its own between moves (the piston moves it again before block entities tick),
     * so an Engine has no time to count; what must hold is that nothing goes wrong.
     */
    private static String clockFlipsToggle(java.util.List<Integer[]> r, int[] phases, int clock, int toggle, int interval, int minMoveFlips) {
        String s = staysOn(r, 0, "the latched source Toggle");
        if (s != null) return s;
        int a = phases[0], b = a + phases[1], c = b + phases[2];
        int stillPulses = risesOf(r, clock, 0, a), stillFlips = flipsOf(r, toggle, 0, a);
        com.ideomancer.ideomod.Ideomod.LOGGER.info("[CIRCUIT] still: {} pulses, {} flips, gaps {}", stillPulses, stillFlips, pulseGaps(r, clock, 0, a));
        if (stillPulses < a / interval - 1) return "while still the clock gave " + stillPulses + " pulses in " + a + " ticks";
        if (stillFlips != stillPulses && stillFlips != stillPulses - 1 && stillFlips != stillPulses + 1)
            return "while still the Toggle flipped " + stillFlips + " times for " + stillPulses + " pulses";
        for (int g : pulseGaps(r, clock, 0, a)) if (g != interval) return "while still the clock's gaps were " + pulseGaps(r, clock, 0, a);
        if (phases[1] > 0) {
            int movePulses = risesOf(r, clock, a, b), moveFlips = flipsOf(r, toggle, a, b);
            com.ideomancer.ideomod.Ideomod.LOGGER.info("[CIRCUIT] moving: {} pulses seen, {} flips (still rate would be {})", movePulses, moveFlips, phases[1] / interval);
            if (moveFlips < minMoveFlips) return "while moving the Toggle flipped only " + moveFlips + " times in " + phases[1] + " ticks";
            if (moveFlips > phases[1] / interval + 2) return "while moving the Toggle flipped " + moveFlips + " times, more than the clock can drive";
            if (moveFlips > movePulses + 2) return "while moving the Toggle flipped " + moveFlips + " times for " + movePulses + " pulses seen";
        }
        int afterPulses = risesOf(r, clock, b + 20, c), afterFlips = flipsOf(r, toggle, b + 20, c);
        java.util.List<Integer> gaps = pulseGaps(r, clock, b + 20, c);
        com.ideomancer.ideomod.Ideomod.LOGGER.info("[CIRCUIT] after: {} pulses, {} flips, gaps {}", afterPulses, afterFlips, gaps);
        if (afterPulses < (c - b - 20) / interval - 1) return "after moving the clock gave only " + afterPulses + " pulses";
        for (int g : gaps) if (g != interval) return "after moving the clock's gaps were " + gaps + " (still: " + interval + ")";
        if (Math.abs(afterFlips - afterPulses) > 1) return "after moving the Toggle flipped " + afterFlips + " times for " + afterPulses + " pulses";
        return null;
    }

    private static Part[] clockToggleCircuit() {
        return new Part[]{part(1, Items.LEVER), engine(2, 10), part(3, Items.LEVER)};
    }

    /** Toggle (latched) -> Engine every 10 ticks -> Toggle: one flip per pulse, steady interval. */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitClockFlipsAToggle(GameTestHelper helper) {
        runCircuit(helper, clockToggleCircuit(), 3, false, (r, ph) -> clockFlipsToggle(r, ph, 1, 2, 10));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitClockFlipsAToggleWhileMoving(GameTestHelper helper) {
        runCircuit(helper, clockToggleCircuit(), 3, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 2, 10, 0));
    }

    private static Part[] timerChainCircuit() {
        return new Part[]{part(1, Items.LEVER), engine(2, 20),
                new Part(3, Items.CLOCK, be -> ((MachineFrameBlockEntity) be).setTimerDuration(5)),
                new Part(4, Items.REPEATER, be -> ((MachineFrameBlockEntity) be).setRepeaterDelay(2)),
                part(5, Items.LEVER)};
    }

    /** Toggle (latched) -> Engine every 20 -> Timer 5 ticks -> Repeater delay 2 -> Toggle: one flip per pulse. */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitTimerChain(GameTestHelper helper) {
        runCircuit(helper, timerChainCircuit(), 5, false, (r, ph) -> {
            String s = clockFlipsToggle(r, ph, 1, 4, 20);
            if (s != null) return s;
            return Math.abs(risesOf(r, 2, 0, ph[0]) - risesOf(r, 1, 0, ph[0])) > 1 ? "the Timer did not fire once per Engine pulse" : null;
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitTimerChainWhileMoving(GameTestHelper helper) {
        runCircuit(helper, timerChainCircuit(), 5, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 20, 0));
    }

    private static Part[] transformerCircuit() {
        return new Part[]{part(1, Items.LEVER),
                new Part(2, Items.COMPARATOR, be -> ((MachineFrameBlockEntity) be).setTransformerLevel(7)),
                part(3, Items.REDSTONE), part(4, Items.REDSTONE)};
    }

    /** The Conductors after a Transformer at 7 hold the same strengths at every still reading. */
    private static String transformerHolds(java.util.List<Integer[]> r, int[] ph) {
        String s = staysOn(r, 0, "the latched source Toggle");
        if (s != null) return s;
        Integer c1 = null, c2 = null;
        for (int k = 10; k < ph[0]; k++) { if (r.get(k)[2] != null) { c1 = r.get(k)[2]; c2 = r.get(k)[3]; } }
        com.ideomancer.ideomod.Ideomod.LOGGER.info("[CIRCUIT] transformer: Conductors at {} and {}", c1, c2);
        if (c1 == null || c1 == 0) return "the first Conductor got no signal from the Transformer";
        if (c2 == null || c2 != c1 - 1) return "the second Conductor read " + c2 + " after " + c1;
        Integer lastMoveTick = null;
        for (int k = 0; k < r.size(); k++) {
            Integer[] row = r.get(k);
            if (row[2] == null) { lastMoveTick = k; continue; }
            if (lastMoveTick != null && k - lastMoveTick <= 3) continue;   // let it settle just after landing
            if (!row[2].equals(c1) || !row[3].equals(c2)) return "at reading " + k + " the Conductors read " + row[2] + "/" + row[3] + " instead of " + c1 + "/" + c2;
        }
        return null;
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitTransformerHoldsItsLevel(GameTestHelper helper) {
        runCircuit(helper, transformerCircuit(), 4, false, IdeomodGameTests::transformerHolds);
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitTransformerHoldsItsLevelWhileMoving(GameTestHelper helper) {
        runCircuit(helper, transformerCircuit(), 4, true, IdeomodGameTests::transformerHolds);
    }

    /** Each wireless test has its own channel: the three run side by side, and a shared channel crossed their signals. */
    private static Part[] wirelessCircuit(Item channel) {
        return new Part[]{part(1, Items.LEVER), engine(2, 10), part(3, channel), part(5, channel), part(6, Items.LEVER)};
    }

    /** Toggle (latched) -> Engine every 10 -> Transmitter ... gap ... Transmitter -> Toggle: one flip per pulse. */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitWirelessFlipsAToggle(GameTestHelper helper) {
        runCircuit(helper, wirelessCircuit(ModBlocks.COBBLED_ODDSTONE.get().asItem()), 6, false, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 10));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitWirelessFlipsAToggleWhileMoving(GameTestHelper helper) {
        runCircuit(helper, wirelessCircuit(ModBlocks.ODDSTONE_BRICKS.get().asItem()), 6, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 10, 0));
    }

    /**
     * The tests run in an empty flat world with nothing over them (see GameTestWorld). Under natural
     * terrain each plot was a pit cut into caves, and gravel from the ceiling fell into the tests:
     * a block of it between the two Transmitters of a wireless circuit failed that test.
     */
    @GameTest(template = EMPTY)
    public static void gameTestWorldIsFlatWithNothingOverhead(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource)) {
            helper.fail("the game test world is not flat: " + level.getChunkSource().getGenerator().getClass().getSimpleName());
            return;
        }
        BlockPos base = helper.absolutePos(new BlockPos(0, 6, 0));
        for (int x = -3; x < 10; x++) {
            for (int z = -3; z < 10; z++) {
                for (int y = base.getY(); y < level.getMaxBuildHeight(); y++) {
                    BlockPos p = new BlockPos(base.getX() + x, y, base.getZ() + z);
                    if (!level.getBlockState(p).isAir()) {
                        helper.fail("there is " + level.getBlockState(p).getBlock() + " over the tests at " + p);
                        return;
                    }
                }
            }
        }
        helper.succeed();
    }

    private static Part[] pulserCircuit() {
        return new Part[]{part(1, Items.LEVER), engine(2, 10), part(3, Items.STONE_BUTTON), part(4, Items.LEVER)};
    }

    /** Toggle (latched) -> Engine every 10 -> Pulser -> Toggle: one flip per pulse. */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitPulserFlipsAToggle(GameTestHelper helper) {
        runCircuit(helper, pulserCircuit(), 4, false, (r, ph) -> clockFlipsToggle(r, ph, 1, 3, 10));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitPulserFlipsAToggleWhileMoving(GameTestHelper helper) {
        runCircuit(helper, pulserCircuit(), 4, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 3, 10, 0));
    }

    /** The same circuits on a slower piston (10 ticks out, 10 back), with time to work between moves. */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitClockFlipsAToggleMovingSlowly(GameTestHelper helper) {
        runCircuit(helper, clockToggleCircuit(), 3, 10, (r, ph) -> clockFlipsToggle(r, ph, 1, 2, 10));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitTimerChainMovingSlowly(GameTestHelper helper) {
        runCircuit(helper, timerChainCircuit(), 5, 10, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 20));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitWirelessFlipsAToggleMovingSlowly(GameTestHelper helper) {
        runCircuit(helper, wirelessCircuit(ModBlocks.COBBLED_ODDSTONE_WALL.get().asItem()), 6, 10, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 10));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits")
    public static void circuitPulserFlipsAToggleMovingSlowly(GameTestHelper helper) {
        runCircuit(helper, pulserCircuit(), 4, 10, (r, ph) -> clockFlipsToggle(r, ph, 1, 3, 10));
    }

    /**
     * The circuits on the fast piston with every move snapped short (a 0-tick flying-machine engine).
     * Landed blocks get ticks of their own between moves here, so the Engine has to keep firing while
     * carried: at least half its still rate (it pauses a tick to settle after each landing).
     */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitClockFlipsAToggleSnapped(GameTestHelper helper) {
        runCircuit(helper, clockToggleCircuit(), 3, 3, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 2, 10, 12));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitTimerChainSnapped(GameTestHelper helper) {
        runCircuit(helper, timerChainCircuit(), 5, 3, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 20, 6));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitTransformerHoldsItsLevelSnapped(GameTestHelper helper) {
        runCircuit(helper, transformerCircuit(), 4, 3, true, IdeomodGameTests::transformerHolds);
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitWirelessFlipsAToggleSnapped(GameTestHelper helper) {
        runCircuit(helper, wirelessCircuit(ModBlocks.ODDSTONE_BRICK_WALL.get().asItem()), 6, 3, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 4, 10, 12));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitPulserFlipsAToggleSnapped(GameTestHelper helper) {
        runCircuit(helper, pulserCircuit(), 4, 3, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 3, 10, 12));
    }

    /** Slower, with time to work between moves: here the Engines have to keep firing while carried. */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitClockFlipsAToggleSnappedSlowly(GameTestHelper helper) {
        runCircuit(helper, clockToggleCircuit(), 3, 10, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 2, 10, 15));
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "circuits0")
    public static void circuitPulserFlipsAToggleSnappedSlowly(GameTestHelper helper) {
        runCircuit(helper, pulserCircuit(), 4, 10, true, (r, ph) -> clockFlipsToggle(r, ph, 1, 3, 10, 15));
    }

    // ==================== Machines that move things, four ways (2026-11-26) ====================
    // The circuits above run each redstone machine standing still, on a slow piston, on a fast piston
    // and with every move snapped short. These do the same for the machine blocks that move things:
    // a row of Pipes between two chests, a row of Fluid Pipes, a Storage pushing items out on a
    // clock, and a Drill. Two rules hold for every one of them: time spent moving counts (a wait is
    // not started again by landing), and landing is not a new signal unless the source was standing
    // there. And nothing carried is lost or doubled.

    /** The four situations: the piston driver's half period in ticks (0 = no piston), and whether every move is snapped short. */
    private enum Way {
        STILL(0, false), SLOW(10, false), FAST(3, false), SNAPPED(3, true);
        final int half; final boolean snap;
        Way(int half, boolean snap) { this.half = half; this.snap = snap; }
    }

    /** How many of this item the container at this place in the test holds (0 if none stands there). */
    private static int countIn(GameTestHelper h, BlockPos at, Item item) {
        int n = 0;
        if (h.getBlockEntity(at) instanceof net.minecraft.world.Container c) {
            for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        }
        return n;
    }

    private static net.minecraft.world.phys.AABB plotBox(GameTestHelper h) {
        return new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(-2, -1, -2)), h.absolutePos(new BlockPos(9, 7, 9)));
    }

    /** How many of this item lie about the test as dropped items. */
    private static int countOnGround(GameTestHelper h, Item item) {
        int n = 0;
        for (net.minecraft.world.entity.item.ItemEntity e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, plotBox(h))) {
            if (e.getItem().is(item)) n += e.getItem().getCount();
        }
        return n;
    }

    /** Empties the test's plot: containers first (so that nothing spills), then every block, then dropped items. */
    private static void clearPlot(GameTestHelper h) {
        for (int pass = 0; pass < 2; pass++) {
            for (int x = 0; x <= 6; x++) for (int y = 0; y <= 4; y++) for (int z = 0; z <= 6; z++) {
                BlockPos at = new BlockPos(x, y, z);
                if (pass == 0) { if (h.getBlockEntity(at) instanceof net.minecraft.world.Container c) c.clearContent(); }
                else if (!h.getBlockState(at).isAir()) h.setBlock(at, Blocks.AIR);
            }
        }
        for (net.minecraft.world.entity.item.ItemEntity e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, plotBox(h))) e.discard();
    }

    /** The height (3 at rest, 4 lifted) at which all five blocks of a lifted row stand, or -1 while any of them is moving. */
    private static int rowHeight(GameTestHelper h, Block rowBlock) {
        for (int y = 3; y <= 4; y++) {
            boolean all = true;
            for (int z = 1; z <= 5 && all; z++) all = h.getBlockState(new BlockPos(1, y, z)).is(rowBlock);
            if (all) return y;
        }
        return -1;
    }

    /**
     * The moving-pipe rig with the test driving the piston: a row of five blocks along z at (1,3,1..5),
     * a sticky piston under its south end lifting and lowering it. times: ticks before the piston
     * starts, ticks it is driven for (a whole number of its cycles), ticks afterwards. eachTick gets
     * the tick number and the row's height (see rowHeight); finish returns what went wrong, or null.
     */
    private static void runLift(GameTestHelper h, Block rowBlock, Way way, int[] times,
                                java.util.function.BiConsumer<Integer, Integer> eachTick, java.util.function.Supplier<String> finish) {
        BlockPos driver = new BlockPos(1, 1, 5);
        h.setBlock(driver, Blocks.STONE);
        h.setBlock(new BlockPos(1, 2, 5), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        for (int z = 1; z <= 5; z++) h.setBlock(new BlockPos(1, 3, z), rowBlock);
        int moveFrom = times[0], moveTo = moveFrom + times[1], end = moveTo + times[2];
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            if (t > end) return;
            if (way.snap) {
                for (int y = 4; y >= 3; y--) for (int z = 1; z <= 5; z++) {
                    if (h.getBlockEntity(new BlockPos(1, y, z)) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity m
                            && !m.isSourcePiston()) m.finalTick();
                }
            }
            if (way.half > 0 && t >= moveFrom && t < moveTo) {
                h.setBlock(driver, ((t - moveFrom) / way.half) % 2 == 0 ? Blocks.REDSTONE_BLOCK : Blocks.STONE);
            } else if (way.half > 0 && t == moveTo) {
                h.setBlock(driver, Blocks.STONE);
            }
            eachTick.accept(t, rowHeight(h, rowBlock));
            if (t == end) {
                String problem = finish.get();
                if (rowHeight(h, rowBlock) != 3) problem = "the row did not come back to rest where it started" + (problem == null ? "" : "; " + problem);
                Ideomod.LOGGER.info("[FOURWAY] ^ {} row, {}: {}", rowBlock.getName().getString(), way, problem == null ? "ok" : problem);
                clearPlot(h);
                if (problem == null) h.succeed(); else h.fail(problem);
            }
        });
    }

    /**
     * Eight cobblestone go from a chest, through a hopper, along a row of five Pipes into a second
     * chest. However the row is moved, there are eight at every moment the row stands (in the chests,
     * the hopper and the pipes together; none on the ground), never more than eight in sight, and all
     * eight in the second chest in the end. On the slow piston and with moves snapped short, where the
     * pipes get ticks of their own between moves, items must also arrive while the row is being moved.
     */
    private static void pipeRowFourWay(GameTestHelper h, Way way) {
        final int n = 8;
        final Item item = Items.COBBLESTONE;
        BlockPos dest = new BlockPos(1, 3, 0), hopper = new BlockPos(2, 3, 5), source = new BlockPos(2, 4, 5);
        h.setBlock(dest, Blocks.CHEST);
        h.setBlock(hopper, Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.WEST));
        h.setBlock(source, Blocks.CHEST);
        ((net.minecraft.world.Container) h.getBlockEntity(source)).setItem(0, new ItemStack(item, n));
        int[] times = {20, 300, 160};
        int[] arrived = {0, 0};   // in the second chest when the piston starts, and when it stops
        String[] problem = {null};
        runLift(h, ModBlocks.MACHINE_PIPE.get(), way, times, (t, height) -> {
            int inDest = countIn(h, dest, item), waiting = countIn(h, source, item) + countIn(h, hopper, item), inPipes = 0;
            for (int y = 3; y <= 4; y++) for (int z = 1; z <= 5; z++) inPipes += countIn(h, new BlockPos(1, y, z), item);
            int onGround = countOnGround(h, item);
            int inSight = inDest + waiting + inPipes + onGround;
            String counts = inDest + " in the second chest, " + inPipes + " in pipes, " + waiting + " in the first chest and hopper, " + onGround + " on the ground";
            if (problem[0] == null) {
                if (inSight > n) problem[0] = "at tick " + t + " there were " + inSight + " cobblestone for " + n + " put in: " + counts;
                else if (height > 0 && inSight != n) problem[0] = "at tick " + t + ", the row standing, there were " + inSight + " cobblestone for " + n + " put in: " + counts;
                else if (onGround > 0) problem[0] = "at tick " + t + " cobblestone lay on the ground: " + counts;
            }
            if (t == times[0]) arrived[0] = inDest;
            if (t == times[0] + times[1]) arrived[1] = inDest;
        }, () -> {
            int inDest = countIn(h, dest, item);
            Ideomod.LOGGER.info("[FOURWAY] pipes {}: {} arrived before the piston started, {} by the time it stopped, {} in the end",
                    way, arrived[0], arrived[1], inDest);
            if (problem[0] != null) return problem[0];
            if ((way == Way.SLOW || way == Way.SNAPPED) && arrived[1] <= arrived[0])
                return "no item reached the second chest in the " + times[1] + " ticks the row was being moved";
            if (inDest != n) return "in the end the second chest holds " + inDest + " of " + n + " cobblestone";
            return null;
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayPipeRowStill(GameTestHelper helper) { pipeRowFourWay(helper, Way.STILL); }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayPipeRowMovingSlowly(GameTestHelper helper) { pipeRowFourWay(helper, Way.SLOW); }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayPipeRowMovingFast(GameTestHelper helper) { pipeRowFourWay(helper, Way.FAST); }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayPipeRowSnapped(GameTestHelper helper) { pipeRowFourWay(helper, Way.SNAPPED); }

    /**
     * Water put into the south end of a row of five Fluid Pipes ends in one of the two cauldrons past
     * its north end (one at each height the row rests at). However the row is moved, the water is in
     * exactly one place at every moment the row stands, never in two, and in a cauldron in the end.
     * On the slow piston and with moves snapped short it must get there while the row is being moved.
     */
    private static void fluidPipeRowFourWay(GameTestHelper h, Way way) {
        BlockPos[] cauldrons = {new BlockPos(1, 3, 0), new BlockPos(1, 4, 0)};
        for (BlockPos c : cauldrons) h.setBlock(c, Blocks.CAULDRON);
        int[] times = {10, 240, 100};
        int[] filledAt = {-1};
        String[] problem = {null};
        runLift(h, ModBlocks.MACHINE_FLUID_PIPE.get(), way, times, (t, height) -> {
            int full = 0, inPipes = 0;
            for (BlockPos c : cauldrons) if (h.getBlockState(c).is(Blocks.WATER_CAULDRON)) full++;
            for (int y = 3; y <= 4; y++) for (int z = 1; z <= 5; z++) {
                if (h.getBlockEntity(new BlockPos(1, y, z)) instanceof MachineFluidPipeBlockEntity pipe && pipe.hasFluid()) inPipes++;
            }
            if (full > 0 && filledAt[0] < 0) filledAt[0] = t;
            if (problem[0] == null) {
                if (full + inPipes > 1) problem[0] = "at tick " + t + " the water was in " + inPipes + " pipe(s) and " + full + " cauldron(s) at once";
                else if (height > 0 && full + inPipes != 1) problem[0] = "at tick " + t + ", the row standing, the water was nowhere";
            }
        }, () -> {
            Ideomod.LOGGER.info("[FOURWAY] fluid pipes {}: a cauldron was filled at tick {}", way, filledAt[0]);
            if (problem[0] != null) return problem[0];
            if (filledAt[0] < 0) return "the water never reached a cauldron";
            if ((way == Way.SLOW || way == Way.SNAPPED) && filledAt[0] > times[0] + times[1])
                return "the water reached a cauldron only at tick " + filledAt[0] + ", after the row had stopped moving";
            return null;
        });
        if (!(h.getBlockEntity(new BlockPos(1, 3, 5)) instanceof MachineFluidPipeBlockEntity first)) { h.fail("no fluid pipe block entity"); return; }
        first.setFluidType(FluidType.WATER);
        first.onFluidReceived(Direction.SOUTH);            // came in from the south, so it heads north
    }

    @GameTest(template = EMPTY, timeoutTicks = 500, batch = "fourway")
    public static void fourWayFluidPipeRowStill(GameTestHelper helper) { fluidPipeRowFourWay(helper, Way.STILL); }

    @GameTest(template = EMPTY, timeoutTicks = 500, batch = "fourway")
    public static void fourWayFluidPipeRowMovingSlowly(GameTestHelper helper) { fluidPipeRowFourWay(helper, Way.SLOW); }

    @GameTest(template = EMPTY, timeoutTicks = 500, batch = "fourway")
    public static void fourWayFluidPipeRowMovingFast(GameTestHelper helper) { fluidPipeRowFourWay(helper, Way.FAST); }

    @GameTest(template = EMPTY, timeoutTicks = 500, batch = "fourway")
    public static void fourWayFluidPipeRowSnapped(GameTestHelper helper) { fluidPipeRowFourWay(helper, Way.SNAPPED); }

    /**
     * Toggle (latched) -> Engine every 10 ticks -> Storage holding 64 cobblestone, on the circuits'
     * strip. A chest stands beside the Storage where the strip rests, a second beside where it is
     * pushed to. Every pulse pushes one item out: standing still, one per pulse into the first chest.
     * Moved, the Engine comes along, so landing is no pulse: never more items out than pulses seen.
     * And the 64 are all there at every moment the strip stands.
     */
    private static void storageFourWay(GameTestHelper h, Way way) {
        final int n = 64;
        final Item item = Items.COBBLESTONE;
        Part[] parts = {part(1, Items.LEVER), engine(2, 10),
                new Part(3, Items.BARREL, be -> ((net.minecraft.world.Container) be).setItem(
                        com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity.FIRST_SLOT, new ItemStack(item, n)))};
        BlockPos chestAtRest = new BlockPos(3, 2, 3), chestPushed = new BlockPos(4, 2, 1);
        int[] times = {100, 240, 100};
        int stillTo = SETTLE + times[0], moveTo = stillTo + times[1];
        int[] out = new int[4];   // items in the chests at SETTLE, when the piston starts, when it stops, 20 ticks later
        String[] problem = {null};
        runCircuit(h, parts, 3, way.half, way.snap, times, () -> {
            h.setBlock(chestAtRest, Blocks.CHEST);
            h.setBlock(chestPushed, Blocks.CHEST);
        }, (t, offset) -> {
            int inChests = countIn(h, chestAtRest, item) + countIn(h, chestPushed, item);
            int inStorage = countIn(h, new BlockPos(3, 2, 2), item) + countIn(h, new BlockPos(4, 2, 2), item);
            int onGround = countOnGround(h, item);
            if (t == SETTLE) out[0] = inChests;
            if (t == stillTo) out[1] = inChests;
            if (t == moveTo) out[2] = inChests;
            if (t == moveTo + 20) out[3] = inChests;
            if (t <= 3 || problem[0] != null) return;   // the Storage is filled at tick 2
            String counts = inStorage + " in the Storage, " + inChests + " in the chests, " + onGround + " on the ground";
            if (inStorage + inChests + onGround > n) problem[0] = "at tick " + t + " there were more than " + n + " cobblestone: " + counts;
            else if (offset >= 0 && inStorage + inChests != n) problem[0] = "at tick " + t + ", the strip standing, the " + n + " cobblestone were " + counts;
        }, (r, ph) -> {
            int a = ph[0], b = a + ph[1], c = b + ph[2];
            int stillPulses = risesOf(r, 1, 0, a), movePulses = risesOf(r, 1, a, b), afterPulses = risesOf(r, 1, b + 20, c);
            int inChests = countIn(h, chestAtRest, item) + countIn(h, chestPushed, item);
            int stillOut = out[1] - out[0], moveOut = out[2] - out[1], afterOut = inChests - out[3];
            Ideomod.LOGGER.info("[FOURWAY] storage {}: still {} items for {} pulses; moving {} for {} seen; after {} for {}",
                    way, stillOut, stillPulses, moveOut, movePulses, afterOut, afterPulses);
            if (problem[0] != null) return problem[0];
            String s = staysOn(r, 0, "the latched source Toggle");
            if (s != null) return s;
            if (Math.abs(stillOut - stillPulses) > 1) return "while still the Storage pushed out " + stillOut + " items for " + stillPulses + " pulses";
            if (ph[1] > 0) {
                if (moveOut > movePulses + 2) return "while moving the Storage pushed out " + moveOut + " items for " + movePulses + " pulses seen";
                if (moveOut > ph[1] / 10 + 2) return "while moving the Storage pushed out " + moveOut + " items, more than the clock can drive";
                if ((way == Way.SLOW || way == Way.SNAPPED) && moveOut < 6) return "while moving the Storage pushed out only " + moveOut + " items in " + ph[1] + " ticks";
            }
            if (Math.abs(afterOut - afterPulses) > 1) return "after moving the Storage pushed out " + afterOut + " items for " + afterPulses + " pulses";
            return null;
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "fourway")
    public static void fourWayStorageStill(GameTestHelper helper) { storageFourWay(helper, Way.STILL); }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "fourway")
    public static void fourWayStorageMovingSlowly(GameTestHelper helper) { storageFourWay(helper, Way.SLOW); }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "fourway")
    public static void fourWayStorageMovingFast(GameTestHelper helper) { storageFourWay(helper, Way.FAST); }

    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "fourway")
    public static void fourWayStorageSnapped(GameTestHelper helper) { storageFourWay(helper, Way.SNAPPED); }

    /**
     * Toggle (latched) -> Drill with a diamond pickaxe, on the circuits' strip, the signal on its west
     * so that it cuts to the east. Ancient debris (113 ticks with that pickaxe, and a block a piston
     * can push) stands in front of it, and a second block in front of where the strip is pushed to.
     * A Drill cannot be moved while it cuts (README, Machine Drill), and its cuts are kept in memory
     * only, so the piston must not get it off the first block: that cut takes its 113 ticks, the strip
     * standing the whole time, however the piston works. Then the strip moves. Where the Drill gets a
     * tick of its own at the far end (slow piston, snapped moves) it takes up the second block at once
     * and holds the strip there for another 113 ticks. One item drops per block cut, and the pickaxe
     * loses one point for each.
     */
    private static void drillFourWay(GameTestHelper h, Way way) {
        final Block ore = Blocks.ANCIENT_DEBRIS;
        final int cutTicks = 113;
        Part[] parts = {part(1, Items.LEVER), part(2, Items.DIAMOND_PICKAXE)};
        BlockPos first = new BlockPos(3, 2, 2), second = new BlockPos(4, 2, 2);
        int[] times = {20, 300, 60};
        // per cut: the tick it was first seen running, the tick its block was gone, where the strip stood
        int[][] cut = {{-1, -1, 0}, {-1, -1, 0}};
        int[] movedAt = {-1};
        String[] problem = {null};
        runCircuit(h, parts, 2, way.half, way.snap, times, () -> {
            h.setBlock(first, ore);
            h.setBlock(second, ore);
        }, (t, offset) -> {
            if (t > 10 && offset != 0 && movedAt[0] < 0) movedAt[0] = t;
            boolean drilling = false;
            for (int x = 2; x <= 3; x++) {
                BlockState s = h.getBlockState(new BlockPos(x, 2, 2));
                if (s.getBlock() instanceof com.ideomancer.ideomod.block.machine.MachineDrillBlock) drilling |= s.getValue(com.ideomancer.ideomod.block.machine.MachineDrillBlock.DRILLING);
            }
            BlockPos[] blocks = {first, second};
            for (int i = 0; i < 2; i++) {
                if (cut[i][1] >= 0) continue;                               // that block is gone
                if (i == 1 && cut[0][1] < 0) break;                         // one cut at a time: the second block is out of reach before the first is gone
                if (h.getBlockState(blocks[i]).isAir()) { cut[i][1] = t; continue; }
                if (cut[i][0] < 0) { if (drilling) { cut[i][0] = t; cut[i][2] = offset; } continue; }
                if (offset != cut[i][2] && problem[0] == null) {
                    problem[0] = "at tick " + t + " the strip was " + (offset < 0 ? "moving" : "at " + offset) + " while the Drill was cutting its "
                            + (i == 0 ? "first" : "second") + " block (begun at tick " + cut[i][0] + " with the strip at " + cut[i][2] + ")";
                }
            }
        }, (r, ph) -> {
            int broken = (cut[0][1] >= 0 ? 1 : 0) + (cut[1][1] >= 0 ? 1 : 0);
            int drops = countOnGround(h, ore.asItem());
            int wear = h.getBlockEntity(new BlockPos(2, 2, 2)) instanceof MachineFrameBlockEntity be ? be.getSpecializationItem().getDamageValue() : -1;
            Ideomod.LOGGER.info("[FOURWAY] drill {}: first cut ticks {}..{}, second {}..{} (strip at {}), strip first moved at tick {}, {} drops, wear {}",
                    way, cut[0][0], cut[0][1], cut[1][0], cut[1][1], cut[1][2], movedAt[0], drops, wear);
            if (problem[0] != null) return problem[0];
            if (cut[0][1] < 0) return "the Drill never cut the block in front of it";
            for (int i = 0; i < 2; i++) {
                if (cut[i][1] < 0) continue;
                int took = cut[i][1] - cut[i][0];
                if (cut[i][0] < 0 || Math.abs(took - cutTicks) > 2)
                    return "the " + (i == 0 ? "first" : "second") + " cut ran from tick " + cut[i][0] + " to " + cut[i][1] + ": " + took + " ticks, not " + cutTicks;
            }
            if (movedAt[0] >= 0 && movedAt[0] < cut[0][1]) return "the strip moved at tick " + movedAt[0] + ", before the first cut was done at tick " + cut[0][1];
            if (way == Way.STILL && broken != 1) return "standing still the Drill cut " + broken + " blocks (the second is out of its reach)";
            if (way != Way.STILL && movedAt[0] < 0) return "the strip never moved after the first cut was done";
            if ((way == Way.SLOW || way == Way.SNAPPED) && broken != 2) return "the Drill did not cut the block in front of where it was pushed to";
            if (drops != broken) return broken + " blocks were cut and " + drops + " items dropped";
            if (wear != broken) return broken + " blocks were cut and the pickaxe lost " + wear + " points";
            return null;
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayDrillStill(GameTestHelper helper) { drillFourWay(helper, Way.STILL); }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayDrillMovingSlowly(GameTestHelper helper) { drillFourWay(helper, Way.SLOW); }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayDrillMovingFast(GameTestHelper helper) { drillFourWay(helper, Way.FAST); }

    @GameTest(template = EMPTY, timeoutTicks = 600, batch = "fourway")
    public static void fourWayDrillSnapped(GameTestHelper helper) { drillFourWay(helper, Way.SNAPPED); }

    /**
     * A pulse of one tick (shorter than the 2-tick reaction time) still counts: a Toggle flips, a Timer
     * fires, a Repeater outputs (for its delay, as a vanilla repeater stretches a short pulse).
     */
    private static void oneTickPulse(GameTestHelper h, Item item, String what) {
        h.setBlock(1, 2, 2, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) h.getBlockEntity(new BlockPos(1, 2, 2))).setItem(0, new ItemStack(item));
        h.runAfterDelay(5, () -> h.setBlock(0, 2, 2, Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(6, () -> h.setBlock(0, 2, 2, Blocks.AIR));
        boolean[] seen = {false};
        int[] tick = {0};
        h.onEachTick(() -> {
            Integer out = outputOf(h.getBlockState(new BlockPos(1, 2, 2)));
            if (out != null && out > 0) seen[0] = true;
            if (++tick[0] == 30) {
                if (seen[0]) h.succeed();
                else h.fail("a one-tick pulse did not " + what, new BlockPos(1, 2, 2));
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 60, batch = "circuits")
    public static void oneTickPulseFlipsAToggle(GameTestHelper helper) { oneTickPulse(helper, Items.LEVER, "flip the Toggle"); }

    @GameTest(template = EMPTY, timeoutTicks = 60, batch = "circuits")
    public static void oneTickPulseStartsATimer(GameTestHelper helper) { oneTickPulse(helper, Items.CLOCK, "start the Timer"); }

    @GameTest(template = EMPTY, timeoutTicks = 60, batch = "circuits")
    public static void oneTickPulseGoesThroughARepeater(GameTestHelper helper) { oneTickPulse(helper, Items.REPEATER, "come out of the Repeater"); }

    @GameTest(template = EMPTY, timeoutTicks = 60, batch = "circuits")
    public static void oneTickPulseFiresAPulser(GameTestHelper helper) { oneTickPulse(helper, Items.STONE_BUTTON, "fire the Pulser"); }

    // ==================== Landing edge cases (final review, 2026-11-19) ====================

    /** A machine block at (x,2,2) made from the Machine Base and an item. */
    private static void machineAt(GameTestHelper h, int x, Item item) {
        h.setBlock(x, 2, 2, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) h.getBlockEntity(new BlockPos(x, 2, 2))).setItem(0, new ItemStack(item));
    }

    /**
     * A piston at (0,2,2) facing east, fired at tick {@code at}. {@code cutShort}: the next tick the moved
     * blocks are snapped to their place (vanilla's finalTick, as when a move is cut short by another
     * piston in a 0-tick engine), farthest first, and the piston is switched off.
     */
    private static void pistonPush(GameTestHelper h, int at, boolean cutShort) {
        h.setBlock(0, 2, 2, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        h.runAfterDelay(at, () -> h.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
        if (cutShort) h.runAfterDelay(at + 1, () -> {
            for (int x = 6; x >= 1; x--) {
                if (h.getBlockEntity(new BlockPos(x, 2, 2)) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity m
                        && !m.isSourcePiston()) m.finalTick();
            }
            h.setBlock(0, 1, 2, Blocks.STONE);
        });
    }

    /**
     * A machine held on by a redstone block is pushed up to a lamp: the lamp lights. (The machine lands
     * before its data is back, silent for that moment; then it has to tell its neighbours it is on.)
     */
    private static void landedMachineLightsALamp(GameTestHelper h, Item item, java.util.function.Consumer<MachineFrameBlockEntity> setup) {
        machineAt(h, 2, item);
        setup.accept((MachineFrameBlockEntity) h.getBlockEntity(new BlockPos(2, 2, 2)));
        h.runAfterDelay(2, () -> h.setBlock(1, 2, 2, Blocks.REDSTONE_BLOCK));   // after: a Timer starts on the edge
        h.setBlock(4, 2, 2, Blocks.REDSTONE_LAMP);
        pistonPush(h, 15, false);
        h.runAfterDelay(40, () -> {
            BlockState lamp = h.getBlockState(new BlockPos(4, 2, 2));
            Integer out = outputOf(h.getBlockState(new BlockPos(3, 2, 2)));
            if (out == null || out <= 0) h.fail("the machine was not on after the move", new BlockPos(3, 2, 2));
            else if (!lamp.getValue(RedstoneLampBlock.LIT)) h.fail("the lamp next to the landed machine stayed dark", new BlockPos(4, 2, 2));
            else h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landedRepeaterLightsALamp(GameTestHelper helper) { landedMachineLightsALamp(helper, Items.REPEATER, be -> {}); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landedTransformerLightsALamp(GameTestHelper helper) { landedMachineLightsALamp(helper, Items.COMPARATOR, be -> {}); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landedTimerLightsALamp(GameTestHelper helper) {
        landedMachineLightsALamp(helper, Items.CLOCK, be -> be.setTimerDuration(200));
    }

    /**
     * A machine and the redstone block feeding it are pushed together, the source farther from the
     * piston (so the machine lands first and the source after it): no new pulse, no flip.
     */
    private static void landingSourceIsNoEdge(GameTestHelper h, Item item, boolean cutShort) {
        machineAt(h, 1, item);
        h.runAfterDelay(2, () -> {
            if (h.getBlockEntity(new BlockPos(1, 2, 2)) instanceof MachineFrameBlockEntity be) be.setTimerDuration(4);
            h.setBlock(2, 2, 2, Blocks.REDSTONE_BLOCK);
        });
        pistonPush(h, 20, cutShort);
        Integer[] before = {null};
        Integer[] last = {null};
        int[] rises = {0}, tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            Integer out = outputOf(h.getBlockState(new BlockPos(1, 2, 2)));
            if (out == null) out = outputOf(h.getBlockState(new BlockPos(2, 2, 2)));
            if (t == 19) before[0] = out;
            if (t >= 20 && out != null) {
                if (last[0] != null && last[0] <= 0 && out > 0) rises[0]++;
                last[0] = out;
            }
            if (t == 60) {
                if (rises[0] > 0) h.fail("the machine fired " + rises[0] + " time(s) when it and its steady source were moved");
                else if (item == Items.LEVER && !java.util.Objects.equals(before[0], last[0])) h.fail("the Toggle flipped when it and its steady source were moved");
                else h.succeed();
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landingSourceDoesNotFireAPulser(GameTestHelper helper) { landingSourceIsNoEdge(helper, Items.STONE_BUTTON, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landingSourceDoesNotFireAPulserCutShort(GameTestHelper helper) { landingSourceIsNoEdge(helper, Items.STONE_BUTTON, true); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landingSourceDoesNotStartATimer(GameTestHelper helper) { landingSourceIsNoEdge(helper, Items.CLOCK, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landingSourceDoesNotStartATimerCutShort(GameTestHelper helper) { landingSourceIsNoEdge(helper, Items.CLOCK, true); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landingSourceDoesNotFlipAToggle(GameTestHelper helper) { landingSourceIsNoEdge(helper, Items.LEVER, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void landingSourceDoesNotFlipAToggleCutShort(GameTestHelper helper) { landingSourceIsNoEdge(helper, Items.LEVER, true); }

    /** A Track and the redstone block beside it are pushed together, the source nearer the piston (it lands after the Track): no pulse. */
    private static void trackLandingIsNoPulse(GameTestHelper h, boolean cutShort) {
        h.setBlock(1, 2, 2, Blocks.REDSTONE_BLOCK);
        h.setBlock(2, 2, 2, ModBlocks.MACHINE_TRACK.get());
        pistonPush(h, 15, cutShort);
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            if (t > 15 && trackPower(h, 3, 2, 2) > 0) { h.fail("the moved Track sent a pulse", new BlockPos(3, 2, 2)); return; }
            if (t == 45) {
                if (trackPower(h, 3, 2, 2) < 0) h.fail("the Track did not arrive", new BlockPos(3, 2, 2));
                else h.succeed();
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void trackLandingNextToItsSourceIsNoPulse(GameTestHelper helper) { trackLandingIsNoPulse(helper, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void trackLandingNextToItsSourceIsNoPulseCutShort(GameTestHelper helper) { trackLandingIsNoPulse(helper, true); }

    /**
     * What must not change: a machine moved up to a redstone block that was standing there already sees a
     * new signal and fires (only a source that moved with it is not new).
     */
    private static void arrivingAtAStandingSourceFires(GameTestHelper h, Item item, boolean cutShort) {
        machineAt(h, 1, item);
        h.setBlock(3, 2, 2, Blocks.REDSTONE_BLOCK);   // not touching the machine until it moves
        h.runAfterDelay(2, () -> {
            if (h.getBlockEntity(new BlockPos(1, 2, 2)) instanceof MachineFrameBlockEntity be) be.setTimerDuration(4);
        });
        pistonPush(h, 15, cutShort);
        boolean[] fired = {false};
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            Integer out = outputOf(h.getBlockState(new BlockPos(2, 2, 2)));
            if (t > 15 && out != null && out > 0) fired[0] = true;
            if (t == 45) {
                if (fired[0]) h.succeed();
                else h.fail("moved up to a redstone block that was there already, the machine did not fire", new BlockPos(2, 2, 2));
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void pulserMovedUpToAStandingSourceFires(GameTestHelper helper) { arrivingAtAStandingSourceFires(helper, Items.STONE_BUTTON, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void pulserSnappedUpToAStandingSourceFires(GameTestHelper helper) { arrivingAtAStandingSourceFires(helper, Items.STONE_BUTTON, true); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void timerMovedUpToAStandingSourceFires(GameTestHelper helper) { arrivingAtAStandingSourceFires(helper, Items.CLOCK, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void timerSnappedUpToAStandingSourceFires(GameTestHelper helper) { arrivingAtAStandingSourceFires(helper, Items.CLOCK, true); }

    // ==================== Arriving beside a signal that is already on (2026-11-25) ====================
    // From play: a Machine Repeater moved by a piston to where a signal was already on did not pick it
    // up, and a Transmitter that did never told its receivers; hit and miss by block. Here every machine
    // block that reads redstone is moved one block to land beside a redstone block that was standing
    // there before the move and stays, in three ways:
    //   PUSHED   a piston at (0,2,2) pushes it east from (1,2,2) to (2,2,2); the piston's arm comes to
    //            rest behind it a moment later, which gives it one more neighbour update after landing.
    //   SNAPPED  the same push cut short the tick after: the arm first, then the block, so the block is
    //            the last thing set down and nothing beside it changes afterwards.
    //   PULLED   a sticky piston pulls it back west from (2,2,2) to (1,2,2); again it is the last thing
    //            to land. (This is the case that failed most in play: nothing nudges the block after.)
    // The source is beside it (south of where it lands), or for a push "ahead" (east). What each test
    // looks at sits around where it lands: a lamp below, a chest, stone or the Machine Piston's arm north.

    private enum Arrive { PUSHED, SNAPPED, PULLED }

    private record Arrival(GameTestHelper h, Arrive how, boolean ahead) {
        BlockPos at() { return how == Arrive.PULLED ? new BlockPos(1, 2, 2) : new BlockPos(2, 2, 2); }
        BlockPos from() { return how == Arrive.PULLED ? new BlockPos(2, 2, 2) : new BlockPos(1, 2, 2); }
        BlockPos source() { return ahead && how != Arrive.PULLED ? at().east() : at().south(); }
        BlockState state() { return h.getBlockState(at()); }
        boolean on() { Integer out = outputOf(state()); return out != null && out > 0; }
    }

    private static final int ARRIVE_SCENERY = 10, ARRIVE_MOVE = 15, ARRIVE_SEEN = 32, ARRIVE_STEP = 14;

    /**
     * Builds it and makes the move. item null: a plain Machine Base. setup runs at tick 2 on the block
     * entity; scenery is built at tick 10, with the source (for a pull the block has been pushed out to
     * where it starts by then, so nothing built beside where it will land touches it early).
     */
    private static void arrive(Arrival a, Item item, java.util.function.Consumer<BlockEntity> setup, Runnable scenery) {
        GameTestHelper h = a.h();
        boolean pull = a.how() == Arrive.PULLED;
        // A glass roof. Loose gravel sometimes falls into the test area from above (seen landing on these
        // tests at about one run in three; nothing in this file places it). Gravel on top of a lit machine
        // block is a solid block the machine powers, and that block powers the sticky piston beside it
        // (a piston also looks at the blocks around the space above it), which then pushed the block
        // away mid-test. Glass carries no power, and the gravel stays on top of it.
        for (int x = 0; x <= 3; x++) for (int z = 1; z <= 3; z++) h.setBlock(x, 4, z, Blocks.GLASS);
        h.setBlock(1, 2, 2, ModBlocks.MACHINE_BLOCK.get());
        if (item != null) ((MachineFrameBlockEntity) h.getBlockEntity(new BlockPos(1, 2, 2))).setItem(0, new ItemStack(item));
        h.setBlock(0, 2, 2, (pull ? Blocks.STICKY_PISTON : Blocks.PISTON).defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        h.runAfterDelay(2, () -> setup.accept(h.getBlockEntity(new BlockPos(1, 2, 2))));
        if (pull) h.runAfterDelay(3, () -> h.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(ARRIVE_SCENERY, () -> {
            scenery.run();
            h.setBlock(a.source(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(ARRIVE_MOVE, () -> h.setBlock(0, 1, 2, pull ? Blocks.STONE : Blocks.REDSTONE_BLOCK));
        if (a.how() == Arrive.SNAPPED) h.runAfterDelay(ARRIVE_MOVE + 1, () -> {
            for (int x = 1; x <= 2; x++) {   // the arm (x=1) first, the block last
                if (h.getBlockEntity(new BlockPos(x, 2, 2)) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity m) m.finalTick();
            }
        });
        // For a failure message: if the block does not stay where it landed, when it left and what the piston saw.
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            if (t < ARRIVE_MOVE + 8 || ARRIVAL_NOTES.containsKey(h)
                    || a.state().getBlock() instanceof com.ideomancer.ideomod.block.machine.AbstractMachineBlock) return;
            BlockPos piston = h.absolutePos(new BlockPos(0, 2, 2));
            StringBuilder note = new StringBuilder("it left its place at tick " + t + "; above where it was: " + h.getBlockState(a.at().above()).getBlock()
                    + "; the piston is " + h.getLevel().getBlockState(piston) + ", signals into it:");
            for (BlockPos from : new BlockPos[]{piston, piston.above()}) {
                for (Direction d : Direction.values()) {
                    int signal = h.getLevel().getSignal(from.relative(d), d);
                    if (signal > 0) note.append(' ').append(from == piston ? "" : "above-").append(d).append('=').append(signal)
                            .append(" from ").append(h.getLevel().getBlockState(from.relative(d)).getBlock());
                }
            }
            ARRIVAL_NOTES.put(h, note.toString());
        });
    }

    private static final java.util.Map<GameTestHelper, String> ARRIVAL_NOTES = new java.util.WeakHashMap<>();

    /** Takes the test's blocks down (an Engine or a Transmitter left running would reach the next tests), then reports. */
    private static void finishArrival(Arrival a, String problem) {
        String note = ARRIVAL_NOTES.put(a.h(), "finished");
        if (problem != null) problem += " (the block where it should be: " + a.state() + (note == null ? "" : "; " + note) + ")";
        for (int x = 0; x <= 6; x++) for (int y = 1; y <= 4; y++) for (int z = 0; z <= 6; z++) a.h().setBlock(x, y, z, Blocks.AIR);
        if (problem == null) a.h().succeed(); else a.h().fail(problem, a.at());
    }

    /** The three steps most of these tests share: seen after landing, the source taken away, the source put back. */
    private static void arrivalSteps(Arrival a, java.util.function.Supplier<String> afterLanding,
                                     java.util.function.Supplier<String> sourceGone, java.util.function.Supplier<String> sourceBack) {
        GameTestHelper h = a.h();
        String[] problem = {null};
        h.runAfterDelay(ARRIVE_SEEN, () -> {
            if (!(a.state().getBlock() instanceof com.ideomancer.ideomod.block.machine.AbstractMachineBlock)) problem[0] = "the block did not arrive";
            else problem[0] = afterLanding.get();
            h.setBlock(a.source(), Blocks.AIR);
        });
        h.runAfterDelay(ARRIVE_SEEN + ARRIVE_STEP, () -> {
            if (problem[0] == null) problem[0] = sourceGone.get();
            h.setBlock(a.source(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(ARRIVE_SEEN + 2 * ARRIVE_STEP, () -> {
            if (problem[0] == null) problem[0] = sourceBack.get();
            finishArrival(a, problem[0]);
        });
    }

    /**
     * Repeater, Transformer, Conductor: they follow their input, so a few ticks after landing they show
     * the signal that was there (and light the lamp below them), go off when it is taken away and come
     * back on with it. onBefore: the block was on when it was moved, fed by a redstone block north of
     * where it started that stays behind (so the side its input was on is empty where it lands).
     */
    private static void arrivingFollowsTheSignal(GameTestHelper h, Item item, Arrive how, boolean ahead, boolean onBefore) {
        Arrival a = new Arrival(h, how, ahead);
        BlockPos lamp = a.at().below();
        arrive(a, item, be -> {}, () -> {
            h.setBlock(lamp, Blocks.REDSTONE_LAMP);
            if (onBefore) h.setBlock(a.from().north(), Blocks.REDSTONE_BLOCK);
        });
        boolean[] wasOn = {false};
        h.runAfterDelay(ARRIVE_MOVE - 1, () -> { Integer out = outputOf(h.getBlockState(a.from())); wasOn[0] = out != null && out > 0; });
        arrivalSteps(a,
                () -> wasOn[0] != onBefore ? "before the move it was " + (wasOn[0] ? "on" : "off")
                        : !a.on() ? "it did not show the signal that was standing where it landed"
                        : !lit(h, lamp) ? "it is on after landing, but the lamp below it is dark" : null,
                () -> a.on() || lit(h, lamp) ? "it stayed on after the signal was taken away" : null,
                () -> !a.on() || !lit(h, lamp) ? "it did not come back on when the signal came back" : null);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void repeaterPushedUpToAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.PUSHED, true, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void repeaterSnappedUpToAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.SNAPPED, true, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void repeaterPushedBesideAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.PUSHED, false, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void repeaterSnappedBesideAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.SNAPPED, false, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void repeaterPulledBesideAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.PULLED, false, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litRepeaterPushedUpToAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.PUSHED, true, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litRepeaterSnappedUpToAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.SNAPPED, true, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litRepeaterPulledBesideAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REPEATER, Arrive.PULLED, false, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void transformerPushedUpToAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.COMPARATOR, Arrive.PUSHED, true, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void transformerSnappedUpToAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.COMPARATOR, Arrive.SNAPPED, true, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void transformerPulledBesideAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.COMPARATOR, Arrive.PULLED, false, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litTransformerPushedUpToAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.COMPARATOR, Arrive.PUSHED, true, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litTransformerSnappedUpToAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.COMPARATOR, Arrive.SNAPPED, true, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litTransformerPulledBesideAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.COMPARATOR, Arrive.PULLED, false, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void conductorPushedUpToAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REDSTONE, Arrive.PUSHED, true, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void conductorSnappedUpToAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REDSTONE, Arrive.SNAPPED, true, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void conductorPulledBesideAStandingSourceTurnsOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REDSTONE, Arrive.PULLED, false, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litConductorPushedUpToAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REDSTONE, Arrive.PUSHED, true, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litConductorSnappedUpToAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REDSTONE, Arrive.SNAPPED, true, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void litConductorPulledBesideAStandingSourceStaysOn(GameTestHelper helper) { arrivingFollowsTheSignal(helper, Items.REDSTONE, Arrive.PULLED, false, true); }

    /**
     * Toggle, Pulser, Timer: they act on a signal turning on. Arriving beside a signal that was standing
     * there is that, once: one rise of the output and no more. A Toggle stays on; a Pulser and a Timer
     * (set to 4 ticks) are off again by the end.
     */
    private static void arrivingActsOnce(GameTestHelper h, Item item, Arrive how, boolean ahead) {
        Arrival a = new Arrival(h, how, ahead);
        arrive(a, item, be -> { if (be instanceof MachineFrameBlockEntity m) m.setTimerDuration(4); }, () -> {});
        int[] rises = {0}, tick = {0}, last = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            Integer out = t > ARRIVE_MOVE ? outputOf(a.state()) : null;   // null until it has landed
            if (out != null) {
                if (last[0] <= 0 && out > 0) rises[0]++;
                last[0] = out;
            }
            if (t == ARRIVE_SEEN + ARRIVE_STEP) {
                String problem = null;
                if (outputOf(a.state()) == null) problem = "the block did not arrive";
                else if (rises[0] != 1) problem = "arriving beside a standing signal, it acted " + rises[0] + " times, expected once";
                else if (item == Items.LEVER && last[0] <= 0) problem = "the Toggle flipped on and off again";
                else if (item != Items.LEVER && last[0] > 0) problem = "its pulse never ended";
                finishArrival(a, problem);
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void togglePushedUpToAStandingSourceFlipsOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.LEVER, Arrive.PUSHED, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void toggleSnappedUpToAStandingSourceFlipsOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.LEVER, Arrive.SNAPPED, true); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void togglePulledBesideAStandingSourceFlipsOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.LEVER, Arrive.PULLED, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void pulserPushedBesideAStandingSourceFiresOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.STONE_BUTTON, Arrive.PUSHED, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void pulserSnappedBesideAStandingSourceFiresOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.STONE_BUTTON, Arrive.SNAPPED, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void pulserPulledBesideAStandingSourceFiresOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.STONE_BUTTON, Arrive.PULLED, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void timerPushedBesideAStandingSourceFiresOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.CLOCK, Arrive.PUSHED, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void timerSnappedBesideAStandingSourceFiresOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.CLOCK, Arrive.SNAPPED, false); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void timerPulledBesideAStandingSourceFiresOnce(GameTestHelper helper) { arrivingActsOnce(helper, Items.CLOCK, Arrive.PULLED, false); }

    /**
     * A Transmitter moved up to a standing signal becomes a source AND its receiver (same channel, a few
     * blocks away, with a lamp on it) comes on at the source's strength less 1; the receiver goes off
     * when the signal is taken away and comes back with it. Each test has its own channel.
     */
    private static void arrivingTransmitterReachesItsReceiver(GameTestHelper h, Item channel, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        BlockPos receiver = new BlockPos(5, 2, 5), lamp = new BlockPos(5, 3, 5);
        h.setBlock(receiver, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) h.getBlockEntity(receiver)).setItem(0, new ItemStack(channel));
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        arrive(a, channel, be -> {}, () -> {});
        java.util.function.Supplier<String> on = () -> {
            BlockState s = a.state(), r = h.getBlockState(receiver);
            var powered = com.ideomancer.ideomod.block.machine.MachineTransmitterBlock.POWERED;
            var isSource = com.ideomancer.ideomod.block.machine.MachineTransmitterBlock.SOURCE;
            if (!s.getValue(powered) || !s.getValue(isSource)) return "the Transmitter beside the signal is not a source: " + s;
            if (!r.getValue(powered) || r.getValue(isSource)) return "the Transmitter is a source, but its receiver is off";
            int strength = ((MachineFrameBlockEntity) h.getBlockEntity(receiver)).getTransmitterSignalStrength();
            if (strength != 14) return "the receiver's strength is " + strength + ", expected 14";
            return lit(h, lamp) ? null : "the lamp on the receiver is dark";
        };
        arrivalSteps(a, on,
                () -> a.on() ? "the source stayed on after the signal was taken away"
                        : outputOf(h.getBlockState(receiver)) > 0 || lit(h, lamp) ? "the receiver stayed on after the signal was taken away" : null,
                () -> { String p = on.get(); return p == null ? null : "when the signal came back: " + p; });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void transmitterPushedBesideAStandingSourceReachesItsReceiver(GameTestHelper helper) {
        arrivingTransmitterReachesItsReceiver(helper, ModBlocks.ODDSTONE_SLAB.get().asItem(), Arrive.PUSHED);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void transmitterSnappedBesideAStandingSourceReachesItsReceiver(GameTestHelper helper) {
        arrivingTransmitterReachesItsReceiver(helper, ModBlocks.ODDSTONE_BRICK_SLAB.get().asItem(), Arrive.SNAPPED);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void transmitterPulledBesideAStandingSourceReachesItsReceiver(GameTestHelper helper) {
        arrivingTransmitterReachesItsReceiver(helper, ModBlocks.COBBLED_ODDSTONE_SLAB.get().asItem(), Arrive.PULLED);
    }

    /**
     * A Transmitter that is already a source (fed by a redstone block left behind) is moved beside
     * another standing signal, into reach of a receiver that could not hear it before: there is none in
     * these small tests, so the receiver is built, unannounced, as the move starts. It
     * must come on: a source tells its channel where it is when it lands.
     */
    private static void arrivingSourceTransmitterAnnouncesItself(GameTestHelper h, Item channel, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        BlockPos receiver = new BlockPos(5, 2, 5);
        arrive(a, channel, be -> {}, () -> h.setBlock(a.from().north(), Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(ARRIVE_MOVE, () -> {
            h.setBlock(receiver, ModBlocks.MACHINE_TRANSMITTER.get());
            ((MachineFrameBlockEntity) h.getBlockEntity(receiver)).setItemDirect(new ItemStack(channel));
        });
        h.runAfterDelay(ARRIVE_SEEN, () -> {
            BlockState s = a.state(), r = h.getBlockState(receiver);
            var powered = com.ideomancer.ideomod.block.machine.MachineTransmitterBlock.POWERED;
            var isSource = com.ideomancer.ideomod.block.machine.MachineTransmitterBlock.SOURCE;
            String problem = !s.is(ModBlocks.MACHINE_TRANSMITTER.get()) ? "the Transmitter did not arrive"
                    : !s.getValue(powered) || !s.getValue(isSource) ? "the Transmitter is no longer a source: " + s
                    : !r.getValue(powered) || r.getValue(isSource) ? "the source landed, but a receiver in reach of where it landed is off" : null;
            finishArrival(a, problem);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void sourceTransmitterPushedBesideAStandingSourceAnnouncesItself(GameTestHelper helper) {
        arrivingSourceTransmitterAnnouncesItself(helper, ModBlocks.ODDSTONE_STAIRS.get().asItem(), Arrive.PUSHED);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void sourceTransmitterSnappedBesideAStandingSourceAnnouncesItself(GameTestHelper helper) {
        arrivingSourceTransmitterAnnouncesItself(helper, ModBlocks.ODDSTONE_BRICK_STAIRS.get().asItem(), Arrive.SNAPPED);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void sourceTransmitterPulledBesideAStandingSourceAnnouncesItself(GameTestHelper helper) {
        arrivingSourceTransmitterAnnouncesItself(helper, ModBlocks.COBBLED_ODDSTONE_STAIRS.get().asItem(), Arrive.PULLED);
    }

    /** An Engine with fuel moved up to a standing signal runs (a pulse every 5 ticks), stops when the signal goes, runs again when it is back. */
    private static void arrivingEngineRuns(GameTestHelper h, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        arrive(a, Items.FURNACE, be -> {
            var e = (com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity) be;
            e.setItem(com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity.FUEL_SLOT, new ItemStack(Items.COAL, 8));
            e.setPulseInterval(5);
        }, () -> {});
        int[] pulses = {0}, last = {0}, mark = {0};
        h.onEachTick(() -> {
            Integer out = outputOf(a.state());
            if (out != null) {
                if (last[0] <= 0 && out > 0) pulses[0]++;
                last[0] = out;
            }
        });
        h.runAfterDelay(ARRIVE_SEEN + 5, () -> mark[0] = pulses[0]);   // the signal has been gone 5 ticks
        arrivalSteps(a,
                () -> pulses[0] < 2 ? "the Engine gave " + pulses[0] + " pulse(s) beside the standing signal, expected at least 2" : null,
                () -> { int since = pulses[0] - mark[0]; mark[0] = pulses[0]; return since > 0 ? "the Engine kept pulsing after the signal was taken away" : null; },
                () -> pulses[0] - mark[0] < 2 ? "the Engine did not run again when the signal came back" : null);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void enginePushedBesideAStandingSourceRuns(GameTestHelper helper) { arrivingEngineRuns(helper, Arrive.PUSHED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void engineSnappedBesideAStandingSourceRuns(GameTestHelper helper) { arrivingEngineRuns(helper, Arrive.SNAPPED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void enginePulledBesideAStandingSourceRuns(GameTestHelper helper) { arrivingEngineRuns(helper, Arrive.PULLED); }

    /**
     * A plain Machine Base moved up to a standing signal shows powered and switches frames off: the frame
     * above where it lands is kept on by a second, unpowered Machine Base above it until the powered
     * one arrives underneath.
     */
    private static void arrivingMachineBaseIsPowered(GameTestHelper h, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        BlockPos frame = a.at().above();
        arrive(a, null, be -> {}, () -> {
            h.setBlock(frame, ModBlocks.IRON_FRAME.get());
            h.setBlock(frame.above(), ModBlocks.MACHINE_BLOCK.get());
        });
        boolean[] frameWasOn = {false};
        h.runAfterDelay(ARRIVE_MOVE, () -> frameWasOn[0] = h.getBlockState(frame).getValue(FrameBlock.ACTIVE));
        arrivalSteps(a,
                () -> !frameWasOn[0] ? "the frame was not on before the move"
                        : !a.state().getValue(MachineFrameBlock.POWERED) ? "the Machine Base beside the standing signal does not show powered"
                        : h.getBlockState(frame).getValue(FrameBlock.ACTIVE) ? "the powered Machine Base did not switch the frame above it off" : null,
                () -> a.state().getValue(MachineFrameBlock.POWERED) ? "the Machine Base stayed powered after the signal was taken away"
                        : !h.getBlockState(frame).getValue(FrameBlock.ACTIVE) ? "the frame stayed off after the signal was taken away" : null,
                () -> !a.state().getValue(MachineFrameBlock.POWERED) || h.getBlockState(frame).getValue(FrameBlock.ACTIVE)
                        ? "the Machine Base did not switch the frame off again when the signal came back" : null);
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machineBasePushedBesideAStandingSourceIsPowered(GameTestHelper helper) { arrivingMachineBaseIsPowered(helper, Arrive.PUSHED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machineBaseSnappedBesideAStandingSourceIsPowered(GameTestHelper helper) { arrivingMachineBaseIsPowered(helper, Arrive.SNAPPED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machineBasePulledBesideAStandingSourceIsPowered(GameTestHelper helper) { arrivingMachineBaseIsPowered(helper, Arrive.PULLED); }

    /** A Machine Piston (or Sticky Piston) landing with a signal on its south face has its arm out to the north; in again when the signal goes. */
    private static void arrivingMachinePistonExtends(GameTestHelper h, Item item, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        BlockPos head = a.at().north();
        arrive(a, item, be -> {}, () -> {});
        java.util.function.BooleanSupplier out = () -> h.getBlockState(head).is(ModBlocks.MACHINE_PISTON_HEAD.get());
        arrivalSteps(a,
                () -> out.getAsBoolean() ? null : "its arm is not out, with a standing signal on the opposite face",
                () -> out.getAsBoolean() ? "its arm stayed out after the signal was taken away" : null,
                () -> out.getAsBoolean() ? null : "its arm did not come out again when the signal came back");
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machinePistonPushedBesideAStandingSourceExtends(GameTestHelper helper) { arrivingMachinePistonExtends(helper, Items.PISTON, Arrive.PUSHED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machinePistonSnappedBesideAStandingSourceExtends(GameTestHelper helper) { arrivingMachinePistonExtends(helper, Items.PISTON, Arrive.SNAPPED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machinePistonPulledBesideAStandingSourceExtends(GameTestHelper helper) { arrivingMachinePistonExtends(helper, Items.PISTON, Arrive.PULLED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machineStickyPistonPushedBesideAStandingSourceExtends(GameTestHelper helper) { arrivingMachinePistonExtends(helper, Items.STICKY_PISTON, Arrive.PUSHED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machineStickyPistonSnappedBesideAStandingSourceExtends(GameTestHelper helper) { arrivingMachinePistonExtends(helper, Items.STICKY_PISTON, Arrive.SNAPPED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void machineStickyPistonPulledBesideAStandingSourceExtends(GameTestHelper helper) { arrivingMachinePistonExtends(helper, Items.STICKY_PISTON, Arrive.PULLED); }

    /** A Machine Drill landing with a signal on its south face cuts the stone on its north face. */
    private static void arrivingDrillCuts(GameTestHelper h, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        BlockPos stone = a.at().north();
        arrive(a, Items.IRON_PICKAXE, be -> {}, () -> h.setBlock(stone, Blocks.STONE));
        h.runAfterDelay(ARRIVE_SEEN + ARRIVE_STEP, () -> {
            String problem = !a.state().is(ModBlocks.MACHINE_DRILL.get()) ? "the Drill did not arrive"
                    : !h.getBlockState(stone).isAir() ? "the Drill did not cut, with a standing signal on the opposite face" : null;
            finishArrival(a, problem);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void drillPushedBesideAStandingSourceCuts(GameTestHelper helper) { arrivingDrillCuts(helper, Arrive.PUSHED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void drillSnappedBesideAStandingSourceCuts(GameTestHelper helper) { arrivingDrillCuts(helper, Arrive.SNAPPED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void drillPulledBesideAStandingSourceCuts(GameTestHelper helper) { arrivingDrillCuts(helper, Arrive.PULLED); }

    /** A Machine Pipe holding an item lands beside a standing signal and a chest: locked, it keeps the item until the signal goes. */
    private static void arrivingPipeIsLocked(GameTestHelper h, Arrive how) {
        Arrival a = new Arrival(h, how, false);
        BlockPos chestPos = a.at().north();
        arrive(a, Items.HOPPER, be -> ((com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) be)
                .setItem(com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity.TRANSIT_SLOT, new ItemStack(Items.COBBLESTONE)),
                () -> placeChest(h, chestPos));
        h.runAfterDelay(ARRIVE_SEEN, () -> {
            var chest = (net.minecraft.world.Container) h.getBlockEntity(chestPos);
            if (!a.state().is(ModBlocks.MACHINE_PIPE.get())) { finishArrival(a, "the Pipe did not arrive"); return; }
            if (cobbleIn(chest) != 0) { finishArrival(a, "the Pipe beside a standing signal was not locked: it passed its item on"); return; }
            h.setBlock(a.source(), Blocks.AIR);
            h.runAfterDelay(ARRIVE_STEP, () ->
                    finishArrival(a, cobbleIn(chest) == 1 ? null : "the Pipe did not pass its item on once the signal was taken away"));
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void pipePushedBesideAStandingSourceIsLocked(GameTestHelper helper) { arrivingPipeIsLocked(helper, Arrive.PUSHED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void pipeSnappedBesideAStandingSourceIsLocked(GameTestHelper helper) { arrivingPipeIsLocked(helper, Arrive.SNAPPED); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void pipePulledBesideAStandingSourceIsLocked(GameTestHelper helper) { arrivingPipeIsLocked(helper, Arrive.PULLED); }

    /**
     * Grabber, Storage, Track: they act each time a signal turns on, like a Toggle. Arriving beside a
     * signal that was standing there is that, once (the Grabber switches on, the Storage pushes one item
     * into the chest north of it, the Track sends one pulse); nothing more when the signal is taken
     * away; and once more when it comes back.
     */
    private static void arrivingCountsAsOnePulse(GameTestHelper h, Item item, Arrive how, String what) {
        Arrival a = new Arrival(h, how, false);
        BlockPos chestPos = a.at().north();
        arrive(a, item, be -> { if (item == Items.BARREL) ((net.minecraft.world.Container) be).setItem(1, new ItemStack(Items.COBBLESTONE, 5)); },
                () -> { if (item == Items.BARREL) placeChest(h, chestPos); });
        int[] trackPulses = {0}, last = {0}, tick = {0};
        h.onEachTick(() -> {
            int power = ++tick[0] > ARRIVE_MOVE ? trackPower(h, a.at().getX(), 2, 2) : -1;
            if (power >= 0) {
                if (last[0] == 0 && power > 0) trackPulses[0]++;
                last[0] = power;
            }
        });
        java.util.function.IntSupplier acted = () -> item == Items.BARREL ? cobbleIn((net.minecraft.world.Container) h.getBlockEntity(chestPos))
                : item == Items.POWERED_RAIL ? trackPulses[0]
                : a.state().getValue(com.ideomancer.ideomod.block.machine.MachineGrabberBlock.POWERED) ? 1 : 0;
        arrivalSteps(a,
                () -> acted.getAsInt() == 1 ? null : "landing beside a standing signal, the " + what + " acted " + acted.getAsInt() + " time(s), expected once",
                () -> acted.getAsInt() == 1 ? null : "the " + what + " acted when the signal was taken away",
                () -> acted.getAsInt() == (item == Items.SLIME_BLOCK ? 0 : 2) ? null : "the " + what + " did not act again when the signal came back");
    }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void grabberPushedBesideAStandingSourceFlipsOnce(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.SLIME_BLOCK, Arrive.PUSHED, "Grabber"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void grabberSnappedBesideAStandingSourceFlipsOnce(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.SLIME_BLOCK, Arrive.SNAPPED, "Grabber"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void grabberPulledBesideAStandingSourceFlipsOnce(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.SLIME_BLOCK, Arrive.PULLED, "Grabber"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void storagePushedBesideAStandingSourcePushesOneItem(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.BARREL, Arrive.PUSHED, "Storage"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void storageSnappedBesideAStandingSourcePushesOneItem(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.BARREL, Arrive.SNAPPED, "Storage"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void storagePulledBesideAStandingSourcePushesOneItem(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.BARREL, Arrive.PULLED, "Storage"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void trackPushedBesideAStandingSourcePulsesOnce(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.POWERED_RAIL, Arrive.PUSHED, "Track"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void trackSnappedBesideAStandingSourcePulsesOnce(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.POWERED_RAIL, Arrive.SNAPPED, "Track"); }

    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "arriving")
    public static void trackPulledBesideAStandingSourcePulsesOnce(GameTestHelper helper) { arrivingCountsAsOnePulse(helper, Items.POWERED_RAIL, Arrive.PULLED, "Track"); }

    /** What must not change: a redstone block pushed up to a Track that is standing still starts a pulse. */
    private static void sourcePushedUpToATrackPulses(GameTestHelper h, boolean cutShort) {
        h.setBlock(1, 2, 2, Blocks.REDSTONE_BLOCK);
        h.setBlock(3, 2, 2, ModBlocks.MACHINE_TRACK.get());
        pistonPush(h, 15, cutShort);
        boolean[] pulsed = {false};
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            if (t > 15 && trackPower(h, 3, 2, 2) > 0) pulsed[0] = true;
            if (t == 45) {
                if (pulsed[0]) h.succeed();
                else h.fail("a redstone block pushed up to a Track did not start a pulse", new BlockPos(3, 2, 2));
            }
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void sourcePushedUpToATrackPulses(GameTestHelper helper) { sourcePushedUpToATrackPulses(helper, false); }

    @GameTest(template = EMPTY, timeoutTicks = 80, batch = "landing")
    public static void sourceSnappedUpToATrackPulses(GameTestHelper helper) { sourcePushedUpToATrackPulses(helper, true); }

    /** Two pulses started at different places and times on one ring of Tracks both die out. */
    private static void twoPulsesDieInALoop(GameTestHelper h, int gap) {
        for (int x = 1; x <= 5; x++)
            for (int z = 1; z <= 5; z++)
                if (x == 1 || x == 5 || z == 1 || z == 5) h.setBlock(x, 1, z, ModBlocks.MACHINE_TRACK.get());
        h.runAfterDelay(2, () -> h.setBlock(0, 1, 1, Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(2 + gap, () -> h.setBlock(6, 1, 3, Blocks.REDSTONE_BLOCK));
        int[] ticks = {0};
        h.onEachTick(() -> {
            if (++ticks[0] < 50) return;
            for (int x = 1; x <= 5; x++)
                for (int z = 1; z <= 5; z++)
                    if ((x == 1 || x == 5 || z == 1 || z == 5) && trackPower(h, x, 1, z) != 0) {
                        h.fail("a pulse was still going round the ring at Track " + x + "," + z, new BlockPos(x, 1, z));
                        return;
                    }
            if (ticks[0] >= 70) h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 120, batch = "tracks")
    public static void twoPulsesDieInALoopGap1(GameTestHelper helper) { twoPulsesDieInALoop(helper, 1); }

    @GameTest(template = EMPTY, timeoutTicks = 120, batch = "tracks")
    public static void twoPulsesDieInALoopGap2(GameTestHelper helper) { twoPulsesDieInALoop(helper, 2); }

    @GameTest(template = EMPTY, timeoutTicks = 120, batch = "tracks")
    public static void twoPulsesDieInALoopGap3(GameTestHelper helper) { twoPulsesDieInALoop(helper, 3); }

    @GameTest(template = EMPTY, timeoutTicks = 120, batch = "tracks")
    public static void twoPulsesDieInALoopGap5(GameTestHelper helper) { twoPulsesDieInALoop(helper, 5); }

    // ==================== Recipes ====================

    /**
     * Shaped recipes come out of the game's recipe manager with the expected
     * item in every slot (read left to right, top to bottom; null = empty) and
     * the expected count. Catches a mistyped item id, which Minecraft would
     * otherwise just log and skip, leaving the item uncraftable.
     */
    @GameTest(template = EMPTY)
    public static void recipesHaveTheirShapes(GameTestHelper helper) {
        Item iron = Items.IRON_INGOT, red = Items.REDSTONE, cu = Items.COPPER_INGOT, nug = Items.IRON_NUGGET;
        Item hollow = ModBlocks.HOLLOW_STONE.get().asItem();
        String problem = checkShaped(helper, "machine_block", ModBlocks.MACHINE_BLOCK.get().asItem(), 1,
                iron, red, iron,
                cu, hollow, cu,
                iron, red, iron);
        if (problem == null) problem = checkShaped(helper, "iron_frame", ModItems.IRON_FRAME.get(), 4,
                iron, nug, iron,
                nug, null, nug,
                iron, nug, iron);
        Item cob = ModBlocks.COBBLED_ODDSTONE.get().asItem(), odd = ModBlocks.ODDSTONE.get().asItem();
        if (problem == null) problem = checkShaped(helper, "oddstone_repulser", ModItems.ODDSTONE_REPULSER.get(), 1,
                cob, cob, cob,
                red, Items.PISTON, odd,
                cob, cob, cob);
        if (problem == null) problem = checkShaped(helper, "oddstone_attractor", ModItems.ODDSTONE_ATTRACTOR.get(), 1,
                cob, cob, cob,
                red, Items.STICKY_PISTON, odd,
                cob, cob, cob);
        Item ball = Items.SLIME_BALL;
        if (problem == null) problem = checkShaped(helper, "odd_slime", ModItems.ODD_SLIME.get(), 1,
                ball, ball, ball,
                ball, odd, ball,
                ball, ball, ball);
        if (problem == null) problem = checkShaped(helper, "placer", ModItems.PLACER.get(), 1,
                cob, cob, cob,
                red, Items.DROPPER, hollow,
                cob, cob, cob);
        Item cuNug = ModItems.COPPER_NUGGET.get();
        if (problem == null) problem = checkShaped(helper, "copper_frame", ModItems.COPPER_FRAME.get(), 4,
                cu, cuNug, cu,
                cuNug, null, cuNug,
                cu, cuNug, cu);
        if (problem == null) problem = checkShaped(helper, "copper_ingot_from_nuggets", cu, 1,
                cuNug, cuNug, cuNug,
                cuNug, cuNug, cuNug,
                cuNug, cuNug, cuNug);
        if (problem == null) {
            Recipe<?> r = helper.getLevel().getRecipeManager()
                    .byKey(new ResourceLocation(Ideomod.MOD_ID, "copper_nugget")).orElse(null);
            ItemStack out = r == null ? ItemStack.EMPTY : r.getResultItem(helper.getLevel().registryAccess());
            if (r == null || r.getIngredients().size() != 1 || !r.getIngredients().get(0).test(new ItemStack(cu))
                    || !out.is(cuNug) || out.getCount() != 9)
                problem = "copper_nugget: expected 1 copper ingot -> 9 copper nuggets, got " + out;
        }
        if (problem != null) helper.fail(problem);
        else helper.succeed();
    }

    private static String checkShaped(GameTestHelper helper, String id, Item result, int count, Item... slots) {
        Recipe<?> recipe = helper.getLevel().getRecipeManager()
                .byKey(new ResourceLocation(Ideomod.MOD_ID, id)).orElse(null);
        if (!(recipe instanceof ShapedRecipe shaped)) return id + ": no shaped recipe loaded";
        if (shaped.getWidth() != 3 || shaped.getHeight() != 3) return id + ": not 3x3";
        ItemStack out = shaped.getResultItem(helper.getLevel().registryAccess());
        if (!out.is(result) || out.getCount() != count) return id + ": makes " + out + ", expected " + count + " " + result;
        for (int i = 0; i < 9; i++) {
            Ingredient ing = shaped.getIngredients().get(i);
            boolean ok = slots[i] == null ? ing.isEmpty() : ing.test(new ItemStack(slots[i]));
            if (!ok) return id + ": slot " + i + " should be " + slots[i];
        }
        return null;
    }

    private static boolean isPoweredPulser(GameTestHelper helper, int ringIndex, int dz) {
        BlockState s = helper.getBlockState(new BlockPos(RING[ringIndex][0], 1, RING[ringIndex][1] + dz));
        return s.is(ModBlocks.MACHINE_PULSER.get()) && s.getValue(MachinePulserBlock.POWERED);
    }

    private static Direction directionTo(BlockPos from, BlockPos to) {
        return Direction.fromDelta(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
    }

    // ==================== Grabbers grab like slime ====================

    /**
     * A switched-on Slime Grabber holds a machine block of another type (here a Machine Piston),
     * as slime does; switched off it doesn't. A vanilla piston pushes the Grabber east; the
     * Machine Piston beside it (north) comes along only when the Grabber is on.
     *
     *   z=1/4: [Machine Piston]          (north of the Grabber)
     *   z=2/5: [piston ->] [Grabber]
     */
    @GameTest(template = EMPTY)
    public static void grabberHoldsOtherMachineBlocksWhenOn(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) for (int z = 0; z <= 5; z++) helper.setBlock(x, 1, z, Blocks.AIR);
        boolean[] on = {true, false};
        for (int lane = 0; lane < 2; lane++) {
            int z = 2 + lane * 3; // lanes apart, so one Grabber can't reach the other lane
            helper.setBlock(1, 1, z, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
            helper.setBlock(2, 1, z, ModBlocks.MACHINE_SLIME_GRABBER.get().defaultBlockState()
                    .setValue(com.ideomancer.ideomod.block.machine.MachineGrabberBlock.POWERED, on[lane]));
            helper.setBlock(2, 1, z - 1, ModBlocks.MACHINE_PISTON.get());
        }
        helper.runAfterDelay(2, () -> { helper.setBlock(0, 1, 2, Blocks.REDSTONE_BLOCK); helper.setBlock(0, 1, 5, Blocks.REDSTONE_BLOCK); });
        helper.runAfterDelay(8, () -> {
            boolean carried = helper.getBlockState(new BlockPos(3, 1, 1)).is(ModBlocks.MACHINE_PISTON.get());
            boolean leftBehind = helper.getBlockState(new BlockPos(2, 1, 4)).is(ModBlocks.MACHINE_PISTON.get());
            if (!carried) helper.fail("a switched-on Grabber did not take the Machine Piston beside it along");
            else if (!leftBehind) helper.fail("a switched-off Grabber took the Machine Piston along");
            else helper.succeed();
        });
    }

    /**
     * A switched-on Grabber is grabbed like slime: a moving machine block does not drag it along
     * (Rule 5, as Rule 2 for real slime). A vanilla piston pushes a Machine Piston west; a
     * switched-on Grabber sits on top of it, and a Machine Sticky Piston behind the Grabber (east).
     * The Machine Piston moves alone; the Grabber and the Sticky Piston stay where they are.
     *
     *   y=2:            [Grabber on] [Sticky Piston]
     *   y=1:  [<- ...]  [Machine Piston] [vanilla piston facing west]
     */
    @GameTest(template = EMPTY)
    public static void pushedMachineBlockLeavesSwitchedOnGrabber(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) for (int y = 1; y <= 3; y++) helper.setBlock(x, y, 2, Blocks.AIR);
        helper.setBlock(4, 1, 2, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST));
        helper.setBlock(3, 1, 2, ModBlocks.MACHINE_PISTON.get());
        helper.setBlock(3, 2, 2, ModBlocks.MACHINE_SLIME_GRABBER.get().defaultBlockState()
                .setValue(com.ideomancer.ideomod.block.machine.MachineGrabberBlock.POWERED, true));
        helper.setBlock(4, 2, 2, ModBlocks.MACHINE_STICKY_PISTON.get());
        helper.runAfterDelay(2, () -> helper.setBlock(5, 1, 2, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            boolean moved = helper.getBlockState(new BlockPos(2, 1, 2)).is(ModBlocks.MACHINE_PISTON.get());
            boolean grabberStayed = helper.getBlockState(new BlockPos(3, 2, 2)).is(ModBlocks.MACHINE_SLIME_GRABBER.get());
            boolean stickyStayed = helper.getBlockState(new BlockPos(4, 2, 2)).is(ModBlocks.MACHINE_STICKY_PISTON.get());
            if (!moved) helper.fail("the Machine Piston was not pushed");
            else if (!grabberStayed) helper.fail("the pushed Machine Piston dragged the switched-on Grabber along");
            else if (!stickyStayed) helper.fail("the Sticky Piston behind the Grabber moved");
            else helper.succeed();
        });
    }

    // ========================================================================
    // MACHINE STORAGE
    // ========================================================================

    private static com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity placeStorage(GameTestHelper helper, BlockPos pos, int cobble) {
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity base = (com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(pos);
        base.setItem(0, new ItemStack(Items.BARREL));
        com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity storage = (com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity) helper.getBlockEntity(pos);
        if (cobble > 0) storage.setItem(1, new ItemStack(Items.COBBLESTONE, cobble));
        return storage;
    }

    private static int cobbleIn(net.minecraft.world.Container container) {
        return container.countItem(Items.COBBLESTONE);
    }

    private static net.minecraft.world.level.block.entity.ChestBlockEntity placeChest(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.CHEST);
        return (net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(pos);
    }

    /** A barrel in a Machine Base makes a Machine Storage; a chest does not. */
    @GameTest(template = EMPTY)
    public static void barrelMakesAMachineStorage(GameTestHelper helper) {
        BlockPos a = new BlockPos(2, 2, 3), b = new BlockPos(4, 2, 3);
        placeStorage(helper, a, 0);
        helper.setBlock(b, ModBlocks.MACHINE_BLOCK.get());
        com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity base = (com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(b);
        base.setItem(0, new ItemStack(Items.CHEST));
        if (!helper.getBlockState(a).is(ModBlocks.MACHINE_STORAGE.get())) helper.fail("a barrel did not make a Machine Storage", a);
        else if (helper.getBlockState(b).is(ModBlocks.MACHINE_STORAGE.get())) helper.fail("a chest made a Machine Storage; only a barrel should", b);
        else helper.succeed();
    }

    /** Each time the signal turns on, one item goes out; holding the signal sends no more. */
    @GameTest(template = EMPTY)
    public static void storagePushesOneItemPerPulse(GameTestHelper helper) {
        BlockPos signal = new BlockPos(1, 2, 3);
        var storage = placeStorage(helper, new BlockPos(2, 2, 3), 5);
        var chest = placeChest(helper, new BlockPos(3, 2, 3));
        helper.runAfterDelay(3, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(14, () -> {
            if (cobbleIn(chest) != 1) helper.fail("held signal: expected 1 item in the chest, found " + cobbleIn(chest));
            helper.setBlock(signal, Blocks.AIR);
        });
        helper.runAfterDelay(18, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(26, () -> {
            if (cobbleIn(chest) != 2) helper.fail("second pulse: expected 2 items in the chest, found " + cobbleIn(chest));
            else if (cobbleIn(storage) != 3) helper.fail("expected 3 items left, found " + cobbleIn(storage));
            else helper.succeed();
        });
    }

    /** With two outputs it takes turns. */
    @GameTest(template = EMPTY)
    public static void storageTakesTurnsBetweenOutputs(GameTestHelper helper) {
        BlockPos signal = new BlockPos(1, 2, 3);
        placeStorage(helper, new BlockPos(2, 2, 3), 5);
        var east = placeChest(helper, new BlockPos(3, 2, 3));
        var north = placeChest(helper, new BlockPos(2, 2, 2));
        helper.runAfterDelay(3, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(7, () -> helper.setBlock(signal, Blocks.AIR));
        helper.runAfterDelay(10, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(16, () -> {
            if (cobbleIn(east) == 1 && cobbleIn(north) == 1) helper.succeed();
            else helper.fail("expected one item each, found east " + cobbleIn(east) + ", north " + cobbleIn(north));
        });
    }

    /** It never pushes to a face that fed it, and forgets that face once the feeder is gone. */
    @GameTest(template = EMPTY, timeoutTicks = 120)
    public static void storageNeverPushesBackToAFeeder(GameTestHelper helper) {
        BlockPos signal = new BlockPos(1, 2, 3), side = new BlockPos(3, 2, 3);
        var storage = placeStorage(helper, new BlockPos(2, 2, 3), 0);
        helper.setBlock(side, ModBlocks.MACHINE_BLOCK.get());
        com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity base = (com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(side);
        base.setItem(0, new ItemStack(Items.HOPPER));
        com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity pipe = (com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(side);
        pipe.setTransitItem(new ItemStack(Items.COBBLESTONE, 2));
        pipe.onItemReceived(Direction.EAST);
        helper.runAfterDelay(30, () -> {
            if (cobbleIn(storage) != 2) helper.fail("the pipe did not fill the Storage: " + cobbleIn(storage));
            helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(50, () -> {
            if (cobbleIn(storage) != 2) helper.fail("the Storage pushed back into the pipe that fed it");
            helper.setBlock(signal, Blocks.AIR);
            helper.setBlock(side, Blocks.AIR);
        });
        helper.runAfterDelay(54, () -> placeChest(helper, side));
        helper.runAfterDelay(58, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(66, () -> {
            net.minecraft.world.level.block.entity.ChestBlockEntity chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(side);
            if (cobbleIn(chest) == 1) helper.succeed();
            else helper.fail("the feeder's face was not forgotten after the pipe went");
        });
    }

    /** One Storage pushing into another sets the direction: the second never pushes back. */
    @GameTest(template = EMPTY)
    public static void storageFedByStorageDoesNotPushBack(GameTestHelper helper) {
        BlockPos forA = new BlockPos(1, 2, 3), forB = new BlockPos(4, 2, 3);
        var a = placeStorage(helper, new BlockPos(2, 2, 3), 5);
        var b = placeStorage(helper, new BlockPos(3, 2, 3), 0);
        helper.runAfterDelay(3, () -> helper.setBlock(forA, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(9, () -> helper.setBlock(forB, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(16, () -> {
            if (cobbleIn(b) == 1 && cobbleIn(a) == 4) helper.succeed();
            else helper.fail("expected 4 and 1, found " + cobbleIn(a) + " and " + cobbleIn(b));
        });
    }

    /** A piston moves it with its contents. */
    @GameTest(template = EMPTY)
    public static void storageMovesWithItsContents(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        placeStorage(helper, from, 7);
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(12, () -> {
            if (!helper.getBlockState(to).is(ModBlocks.MACHINE_STORAGE.get())) { helper.fail("the Storage did not move", to); return; }
            com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity moved = (com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity) helper.getBlockEntity(to);
            if (cobbleIn(moved) == 7) helper.succeed();
            else helper.fail("the contents did not move with it: " + cobbleIn(moved));
        });
    }

    /**
     * Saved and loaded mid-move (a world closed and reopened while it slides): it still lands with its
     * contents. The test does what a reload does to the moving block: saves it, forgets the in-memory
     * copy, and loads a fresh moving block from the save.
     */
    @GameTest(template = EMPTY)
    public static void storageReloadedMidMoveKeepsItsContents(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        placeStorage(helper, from, 7);
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        boolean[] reloaded = {false};
        helper.onEachTick(() -> {
            if (reloaded[0]) return;
            net.minecraft.server.level.ServerLevel level = helper.getLevel();
            BlockPos abs = helper.absolutePos(to);
            if (!(level.getBlockEntity(abs) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving)) return;
            reloaded[0] = true;
            net.minecraft.nbt.CompoundTag saved = moving.saveWithFullMetadata();
            com.ideomancer.ideomod.block.movement.MovingBlockEntityData.retrieve(level.dimension().location().toString(), abs);
            net.minecraft.world.level.block.state.BlockState state = level.getBlockState(abs);
            level.removeBlockEntity(abs);
            net.minecraft.world.level.block.entity.BlockEntity loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(abs, state, saved);
            if (loaded == null) { helper.fail("the moving block could not be loaded from its save", to); return; }
            level.setBlockEntity(loaded);
        });
        helper.runAfterDelay(14, () -> {
            if (!reloaded[0]) { helper.fail("never caught the Storage mid-move", to); return; }
            if (!helper.getBlockState(to).is(ModBlocks.MACHINE_STORAGE.get())) { helper.fail("the Storage did not land as a Storage", to); return; }
            com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity moved = (com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity) helper.getBlockEntity(to);
            if (cobbleIn(moved) == 7 && moved.getItem(0).is(Items.BARREL)) helper.succeed();
            else helper.fail("reloaded mid-move, it landed with " + cobbleIn(moved) + " cobblestone and " + moved.getItem(0) + " in its slot");
        });
    }

    /** Broken, it spills what it holds. */
    @GameTest(template = EMPTY)
    public static void brokenStorageSpillsItsContents(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 3);
        placeStorage(helper, pos, 5);
        helper.runAfterDelay(2, () -> helper.destroyBlock(pos));
        helper.runAfterDelay(4, () -> {
            helper.assertItemEntityPresent(Items.COBBLESTONE, pos, 3.0);
            helper.succeed();
        });
    }

    /** Taking the barrel out makes it a Machine Base again and drops what it held. */
    @GameTest(template = EMPTY)
    public static void takingTheBarrelOutDropsTheContents(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 3);
        var storage = placeStorage(helper, pos, 5);
        helper.runAfterDelay(2, () -> storage.setItem(0, ItemStack.EMPTY));
        helper.runAfterDelay(4, () -> {
            helper.assertBlockPresent(ModBlocks.MACHINE_BLOCK.get(), pos);
            helper.assertItemEntityPresent(Items.COBBLESTONE, pos, 3.0);
            helper.succeed();
        });
    }

    // ========================================================================
    // PORTALS: frames are Cobbled Oddstone
    // ========================================================================

    /** An upright 5x5 ring (3x3 opening) in the x-y plane at z = 3: frame block on the edges, corner at the corners. */
    // Tests that build a portal run in their own batch ("portals"). Tests sit side by side in a grid whose
    // order changes between runs, and a neighbour moving Cobbled Oddstone drags any Cobbled Oddstone in line
    // with it up to 12 blocks away (sympathetic movement), which pulled portal frames apart at random.
    private static void buildPortalRing(GameTestHelper helper, Block frame, Block corner) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                boolean edgeX = x == 1 || x == 5, edgeY = y == 1 || y == 5;
                if (edgeX && edgeY) helper.setBlock(x, y, 3, corner);
                else if (edgeX || edgeY) helper.setBlock(x, y, 3, frame);
                else helper.setBlock(x, y, 3, Blocks.AIR);
            }
        }
    }

    private static boolean lightPortal(GameTestHelper helper, int x, int y, int z) {
        return com.ideomancer.ideomod.block.portal.OddstonePortalHandler.tryActivate(
                helper.getLevel(), helper.absolutePos(new BlockPos(x, y, z)));
    }

    /** A Cobbled Oddstone ring with mineral corners lights, and breaking one frame block closes it. */
    @GameTest(template = EMPTY, batch = "portals")
    public static void cobbledOddstoneRingLightsAndClosesWhenBroken(GameTestHelper helper) {
        buildPortalRing(helper, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.IRON_BLOCK);
        if (!lightPortal(helper, 2, 1, 3)) {
            helper.fail("a Cobbled Oddstone ring with iron corners did not light", new BlockPos(2, 1, 3));
            return;
        }
        if (!helper.getBlockState(new BlockPos(3, 3, 3)).is(ModBlocks.ODDSTONE_PORTAL.get())) {
            helper.fail("the opening did not fill with portal", new BlockPos(3, 3, 3));
            return;
        }
        helper.setBlock(2, 1, 3, Blocks.AIR);
        helper.runAfterDelay(4, () -> {
            if (helper.getBlockState(new BlockPos(3, 3, 3)).is(ModBlocks.ODDSTONE_PORTAL.get())) {
                helper.fail("the portal stayed lit after a frame block was broken", new BlockPos(3, 3, 3));
            } else {
                helper.succeed();
            }
        });
    }

    /**
     * Two portals registered at an address whose blocks are gone (removed without being broken: a world
     * edit, a deleted region) don't hold the address: a new ring with that address still lights, and the
     * two registrations are dropped.
     */
    @GameTest(template = EMPTY, batch = "portals")
    public static void portalsThatAreGoneDoNotHoldTheirAddress(GameTestHelper helper) {
        String address = String.join(",", java.util.Collections.nCopies(4, "minecraft:netherite_block"));
        var data = com.ideomancer.ideomod.block.portal.OddstonePortalSavedData.get(helper.getLevel());
        BlockPos a = helper.absolutePos(new BlockPos(1, 8, 1)), b = helper.absolutePos(new BlockPos(1, 8, 5));
        data.registerPortal(address, a, "Z", a.above(), 1, 1);
        data.registerPortal(address, b, "Z", b.above(), 1, 1);
        buildPortalRing(helper, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.NETHERITE_BLOCK);
        if (!lightPortal(helper, 2, 1, 3)) {
            helper.fail("a ring whose address was held by two portals that are gone did not light", new BlockPos(2, 1, 3));
        } else if (data.getPortal(a) != null || data.getPortal(b) != null) {
            helper.fail("the registrations of the portals that are gone were kept");
        } else {
            helper.succeed();
        }
    }

    /** The same ring as buildPortalRing, at any z. */
    private static void buildPortalRingAt(GameTestHelper helper, int z, Block frame, Block corner) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                boolean edgeX = x == 1 || x == 5, edgeY = y == 1 || y == 5;
                if (edgeX && edgeY) helper.setBlock(x, y, z, corner);
                else if (edgeX || edgeY) helper.setBlock(x, y, z, frame);
                else helper.setBlock(x, y, z, Blocks.AIR);
            }
        }
    }

    /** Whether an entity is in the opening of the far ring (z = 5) of a linked pair. */
    private static boolean atFarPortal(GameTestHelper helper, net.minecraft.world.entity.Entity entity) {
        BlockPos at = entity.blockPosition();
        BlockPos a = helper.absolutePos(new BlockPos(2, 2, 5)), b = helper.absolutePos(new BlockPos(4, 4, 5));
        return at.getX() >= Math.min(a.getX(), b.getX()) && at.getX() <= Math.max(a.getX(), b.getX())
                && at.getY() >= a.getY() && at.getY() <= b.getY()
                && at.getZ() >= Math.min(a.getZ(), b.getZ()) && at.getZ() <= Math.max(a.getZ(), b.getZ());
    }

    /** Two rings with the same corners, at z = 1 and z = 5: a linked pair. */
    private static boolean buildLinkedPair(GameTestHelper helper, Block corner) {
        buildPortalRingAt(helper, 1, ModBlocks.COBBLED_ODDSTONE.get(), corner);
        buildPortalRingAt(helper, 5, ModBlocks.COBBLED_ODDSTONE.get(), corner);
        return lightPortal(helper, 2, 1, 1) && lightPortal(helper, 2, 1, 5);
    }

    /**
     * Copper corners count as copper whatever their oxidation: a corner that weathers keeps the portal
     * open, and a ring with oxidized (and waxed) corners links to one with fresh copper corners.
     */
    @GameTest(template = EMPTY, batch = "portals")
    public static void oxidisedCopperCornersStillCountAsCopper(GameTestHelper helper) {
        buildPortalRingAt(helper, 1, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.COPPER_BLOCK);
        buildPortalRingAt(helper, 5, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.OXIDIZED_COPPER);
        helper.setBlock(1, 1, 5, Blocks.WAXED_WEATHERED_COPPER);
        if (!lightPortal(helper, 2, 1, 1)) { helper.fail("the copper ring did not light"); return; }
        if (!lightPortal(helper, 2, 1, 5)) { helper.fail("the oxidized ring did not light"); return; }
        helper.setBlock(5, 5, 1, Blocks.EXPOSED_COPPER);   // a corner of the first ring weathers
        helper.runAfterDelay(4, () -> {
            if (!helper.getBlockState(new BlockPos(3, 3, 1)).is(ModBlocks.ODDSTONE_PORTAL.get())) {
                helper.fail("the portal closed when a copper corner oxidized", new BlockPos(3, 3, 1)); return;
            }
            var data = com.ideomancer.ideomod.block.portal.OddstonePortalSavedData.get(helper.getLevel());
            var near = data.getPortal(helper.absolutePos(new BlockPos(1, 1, 1)));
            if (near == null || !near.isLinked()) helper.fail("the fresh and oxidized copper rings did not link");
            else helper.succeed();
        });
    }

    /** Oddstone placed against a portal's face isn't part of its frame: removing it leaves the portal open. */
    @GameTest(template = EMPTY, batch = "portals")
    public static void oddstoneAgainstThePortalFaceIsNotFrame(GameTestHelper helper) {
        // Coal corners: no other test uses them. Tests run side by side, and a portal with the same
        // corners as another test's would link to it and be affected when that one closes.
        buildPortalRingAt(helper, 2, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.COAL_BLOCK);
        if (!lightPortal(helper, 2, 1, 2)) { helper.fail("the ring did not light"); return; }
        helper.setBlock(3, 3, 3, ModBlocks.COBBLED_ODDSTONE.get());
        helper.runAfterDelay(2, () -> helper.setBlock(3, 3, 3, Blocks.AIR));
        helper.runAfterDelay(6, () -> {
            if (helper.getBlockState(new BlockPos(3, 3, 2)).is(ModBlocks.ODDSTONE_PORTAL.get())) helper.succeed();
            else helper.fail("removing Oddstone from the portal's face closed it", new BlockPos(3, 3, 2));
        });
    }

    /**
     * Like a nether portal, a dropped item goes through to the linked portal (arriving as a fresh
     * copy with the same UUID); and it stays there after the cooldown instead of bouncing back,
     * because staying inside keeps the cooldown up.
     */
    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "portals")
    public static void itemGoesThroughALinkedPortalAndStays(GameTestHelper helper) {
        if (!buildLinkedPair(helper, Blocks.EMERALD_BLOCK)) { helper.fail("the linked pair did not light"); return; }
        net.minecraft.world.entity.item.ItemEntity item = helper.spawnItem(Items.DIAMOND, 3.5F, 2.2F, 1.5F);
        item.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        java.util.UUID id = item.getUUID();
        helper.runAfterDelay(5, () -> {
            net.minecraft.world.entity.Entity e = helper.getLevel().getEntity(id);
            if (e == null) helper.fail("the item was lost");
            else if (!atFarPortal(helper, e)) helper.fail("the item did not go through to the linked portal");
        });
        helper.runAfterDelay(120, () -> {
            net.minecraft.world.entity.Entity e = helper.getLevel().getEntity(id);
            if (e == null) helper.fail("the item was lost");
            else if (!atFarPortal(helper, e)) helper.fail("the item bounced back after the cooldown");
            else helper.succeed();
        });
    }

    /** Like a nether portal, a mob goes through to the linked portal. */
    @GameTest(template = EMPTY, batch = "portals")
    public static void mobGoesThroughALinkedPortal(GameTestHelper helper) {
        if (!buildLinkedPair(helper, Blocks.DIAMOND_BLOCK)) { helper.fail("the linked pair did not light"); return; }
        net.minecraft.world.entity.Mob pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new net.minecraft.world.phys.Vec3(3.5, 2, 1.5));
        java.util.UUID id = pig.getUUID();
        helper.runAfterDelay(5, () -> {
            net.minecraft.world.entity.Entity e = helper.getLevel().getEntity(id);
            if (e != null && atFarPortal(helper, e)) helper.succeed();
            else helper.fail("the pig did not go through to the linked portal");
        });
    }

    /**
     * The ender pearl that lights a portal is used up, even when that portal links at once and the
     * pearl is still inside its opening: it must not go through and turn up at the partner (where it
     * would land and teleport its thrower). Ring A is lit first; a pearl dropped just inside ring B's
     * opening onto its bottom frame lights B, and that pearl (same UUID: a portal copy keeps it) must
     * not exist anywhere afterwards.
     */
    @GameTest(template = EMPTY, batch = "portals")
    public static void pearlThatLightsAPortalDoesNotGoThrough(GameTestHelper helper) {
        buildPortalRingAt(helper, 1, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.AMETHYST_BLOCK);
        buildPortalRingAt(helper, 5, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.AMETHYST_BLOCK);
        if (!lightPortal(helper, 2, 1, 1)) { helper.fail("ring A did not light"); return; }
        net.minecraft.world.entity.projectile.ThrownEnderpearl pearl =
                new net.minecraft.world.entity.projectile.ThrownEnderpearl(net.minecraft.world.entity.EntityType.ENDER_PEARL, helper.getLevel());
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2.3, 5.5));
        pearl.moveTo(at.x, at.y, at.z, 0, 0);
        pearl.setDeltaMovement(0, -0.5, 0);
        helper.getLevel().addFreshEntity(pearl);
        java.util.UUID id = pearl.getUUID();
        int[] ticks = {0};
        helper.onEachTick(() -> {
            if (++ticks[0] < 2) return;
            net.minecraft.world.entity.Entity e = helper.getLevel().getEntity(id);
            if (e != null && !e.isRemoved()) {
                helper.fail("the pearl that lit ring B went on (at " + e.blockPosition() + ") instead of being used up");
            } else if (ticks[0] >= 10) {
                if (!helper.getBlockState(new BlockPos(3, 3, 5)).is(ModBlocks.ODDSTONE_PORTAL.get())) helper.fail("the pearl did not light ring B");
                else helper.succeed();
            }
        });
    }

    /** An empty boat goes through too, arriving as a fresh copy (so clients don't slide it the whole way). */
    @GameTest(template = EMPTY, batch = "portals")
    public static void boatGoesThroughALinkedPortal(GameTestHelper helper) {
        if (!buildLinkedPair(helper, Blocks.GOLD_BLOCK)) { helper.fail("the linked pair did not light"); return; }
        net.minecraft.world.entity.Entity boat = helper.spawn(net.minecraft.world.entity.EntityType.BOAT, new net.minecraft.world.phys.Vec3(3.5, 2, 1.5));
        java.util.UUID id = boat.getUUID();
        helper.runAfterDelay(5, () -> {
            net.minecraft.world.entity.Entity e = helper.getLevel().getEntity(id);
            if (e == null) helper.fail("the boat was lost");
            else if (!atFarPortal(helper, e)) helper.fail("the boat did not go through to the linked portal");
            else if (e == boat) helper.fail("the boat was moved, not put down fresh; clients would slide it");
            else helper.succeed();
        });
    }

    /**
     * An unlinked portal scatters an item far away, but does not destroy it (the damage is for living things):
     * the item is moved on, as a fresh copy in the far chunk, not killed. (The far chunk generates slowly in
     * the test server, so this checks how the item left rather than finding where it landed.)
     */
    @GameTest(template = EMPTY, batch = "portals")
    public static void unlinkedPortalScattersAnItemWithoutDestroyingIt(GameTestHelper helper) {
        buildPortalRing(helper, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.LAPIS_BLOCK);
        if (!lightPortal(helper, 2, 1, 3)) { helper.fail("the portal did not light"); return; }
        net.minecraft.world.entity.item.ItemEntity item = helper.spawnItem(Items.DIAMOND, 3.5F, 2.2F, 3.5F);
        helper.runAfterDelay(5, () -> {
            var reason = item.getRemovalReason();
            if (reason == null) helper.fail("the item did not go through the portal");
            else if (reason != net.minecraft.world.entity.Entity.RemovalReason.CHANGED_DIMENSION) helper.fail("the item was destroyed (" + reason + ")");
            else helper.succeed();
        });
    }

    /**
     * An unlinked portal throws things onto the surface: the spot it picks (hundreds of blocks away,
     * in a chunk nobody has loaded) has open space at the landing block and something solid under it.
     */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void unlinkedPortalLandsOnTheSurface(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos target = com.ideomancer.ideomod.block.portal.OddstonePortalBlock.findScatterTarget(level, helper.absolutePos(new BlockPos(2, 2, 2)));
        if (target == null) { helper.fail("no landing spot found in the overworld"); return; }
        net.minecraft.world.level.block.state.BlockState at = level.getBlockState(target), below = level.getBlockState(target.below());
        if (target.getY() <= level.getMinBuildHeight() + 1) helper.fail("landed at the bottom of the world: " + target);
        else if (at.blocksMotion()) helper.fail("landed inside " + at + " at " + target);
        else if (!below.blocksMotion() && below.getFluidState().isEmpty()) helper.fail("landed in the air above " + below + " at " + target);
        else helper.succeed();
    }

    /**
     * Unlinked throws are random: 24 throws from one spot land at 24 different places, every one
     * scatter_distance_min to _max blocks away, spread over at least three of the four compass
     * quarters and over a wide band of distances.
     */
    // Own batch: these generate far-off chunks, and kept apart they leave the other tests' layout as it was.
    /**
     * Eight different items dropped into an unlinked portal at once are all thrown at once, each to its own
     * random spot. A spot whose chunk isn't loaded loads nothing: the item waits in the list (ScatterQueue)
     * and lands there, on the ground, when that chunk loads.
     */
    // Own batch: the other throw tests generate dozens of far chunks at once, and a waiting item only lands
    // once its chunk's entities are running, which needs the land round it generated too.
    @GameTest(template = EMPTY, timeoutTicks = 1500, batch = "portal_stream")
    public static void unlinkedPortalThrowsAStreamThatWaitsForItsChunks(GameTestHelper helper) {
        buildPortalRing(helper, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.RAW_GOLD_BLOCK);
        if (!lightPortal(helper, 2, 1, 3)) { helper.fail("the ring did not light"); return; }
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        Item[] items = {Items.DIRT, Items.SAND, Items.GRAVEL, Items.OAK_LOG, Items.STICK, Items.APPLE, Items.BREAD, Items.BONE};
        java.util.List<net.minecraft.world.entity.item.ItemEntity> dropped = new java.util.ArrayList<>();
        for (Item item : items) dropped.add(helper.spawnItem(item, 3.5F, 2.2F, 3.5F));
        java.util.Map<java.util.UUID, com.ideomancer.ideomod.block.portal.ScatterQueue.Waiting> waiting = new java.util.HashMap<>();
        helper.runAfterDelay(5, () -> {
            long thrown = dropped.stream().filter(e -> e.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.CHANGED_DIMENSION).count();
            if (thrown != 8) { helper.fail(thrown + " of 8 items were thrown out at once (8 expected)"); return; }
            java.util.Set<java.util.UUID> ours = new java.util.HashSet<>();
            for (var e : dropped) ours.add(e.getUUID());
            for (var w : com.ideomancer.ideomod.block.portal.ScatterQueue.get(level).all()) {
                java.util.UUID id = w.entity().getUUID("UUID");
                if (ours.contains(id)) waiting.put(id, w);
            }
            if (waiting.isEmpty()) { helper.fail("none of the 8 items is waiting for its chunk: were their far chunks all loaded?"); return; }
            // Someone goes there: the chunks stay loaded, as they do round a player.
            for (var w : waiting.values()) {
                level.setChunkForced(w.x() >> 4, w.z() >> 4, true);
                // The land round it too, made here and now. Chunks are otherwise made on other threads in their
                // own time, while the test server runs its ticks as fast as it can: on a busy machine the
                // 1200 ticks below were over before the chunk's entities were running (seen 2026-11-26).
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.getChunk((w.x() >> 4) + dx, (w.z() >> 4) + dz);
            }
        });
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] <= 6 || waiting.isEmpty()) return;
            boolean allIn = waiting.keySet().stream().allMatch(id -> level.getEntity(id) != null);
            if (!allIn && tick[0] < 1206) return;   // up to a minute: the chunks and the land round them generate, then a once-a-second check
            for (var entry : waiting.entrySet()) {
                net.minecraft.world.entity.Entity e = level.getEntity(entry.getKey());
                var w = entry.getValue();
                if (e == null) {
                    var still = com.ideomancer.ideomod.block.portal.ScatterQueue.get(level).all().stream()
                            .filter(x -> x.entity().getUUID("UUID").equals(entry.getKey())).findFirst();
                    long ck = net.minecraft.world.level.ChunkPos.asLong(w.x() >> 4, w.z() >> 4);
                    helper.fail("an item waiting at " + w.x() + "," + w.z() + " did not land when its chunk loaded ("
                            + (still.isPresent() ? "still waiting, tries " + still.get().tries() + " at " + still.get().x() + "," + still.get().z() : "no longer waiting")
                            + "; chunk loaded " + (level.getChunkSource().getChunkNow(w.x() >> 4, w.z() >> 4) != null)
                            + ", entities ticking " + level.isPositionEntityTicking(new BlockPos(w.x(), 64, w.z())) + ")");
                    return;
                }
                if (Math.abs(e.getX() - (w.x() + 0.5)) > 1.5 || Math.abs(e.getZ() - (w.z() + 0.5)) > 1.5) {
                    helper.fail("an item waiting at " + w.x() + "," + w.z() + " landed at " + e.blockPosition());
                    return;
                }
            }
            for (var w : com.ideomancer.ideomod.block.portal.ScatterQueue.get(level).all()) {
                if (waiting.containsKey(w.entity().getUUID("UUID"))) { helper.fail("a landed item is still on the waiting list"); return; }
            }
            Ideomod.LOGGER.info("[GameTest] stream: 8 thrown at once, {} waited for their chunks and landed when loaded", waiting.size());
            for (var w : waiting.values()) level.setChunkForced(w.x() >> 4, w.z() >> 4, false);
            helper.succeed();
        });
    }

    /** The waiting list is saved with the world: written out and read back, everything on it is still there. */
    @GameTest(template = EMPTY, batch = "portal_throws")
    public static void scatterWaitingListIsSavedWithTheWorld(GameTestHelper helper) {
        var q = new com.ideomancer.ideomod.block.portal.ScatterQueue();
        for (int i = 0; i < 3; i++) {
            var item = new net.minecraft.world.entity.item.ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.DIAMOND, i + 1));
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            item.save(tag);
            q.add(new com.ideomancer.ideomod.block.portal.ScatterQueue.Waiting(1000 + i * 40, -500, new BlockPos(5, 64, 5), i, tag));
        }
        var back = com.ideomancer.ideomod.block.portal.ScatterQueue.load(q.save(new net.minecraft.nbt.CompoundTag()));
        java.util.Set<String> before = new java.util.HashSet<>(), after = new java.util.HashSet<>();
        for (var w : q.all()) before.add(w.x() + "," + w.z() + "," + w.origin() + "," + w.tries() + "," + w.entity());
        for (var w : back.all()) after.add(w.x() + "," + w.z() + "," + w.origin() + "," + w.tries() + "," + w.entity());
        if (!before.equals(after)) helper.fail("the waiting list changed when saved and read back: " + before + " -> " + after);
        else helper.succeed();
    }

    /**
     * A thrown thing whose spot turns out to be void (the End) gets another spot; after the last try it is
     * put back where it went in, as a throw with nowhere to land always was.
     */
    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "portal_throws")
    public static void scatterIntoTheVoidTriesAgainThenComesBack(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel end = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
        if (end == null) { helper.fail("no End on this server"); return; }
        var q = com.ideomancer.ideomod.block.portal.ScatterQueue.get(end);
        BlockPos origin = new BlockPos(0, 80, 0);
        net.minecraft.nbt.CompoundTag first = new net.minecraft.nbt.CompoundTag(), last = new net.minecraft.nbt.CompoundTag();
        var a = new net.minecraft.world.entity.item.ItemEntity(end, 0, 0, 0, new ItemStack(Items.EMERALD));
        var b = new net.minecraft.world.entity.item.ItemEntity(end, 0, 0, 0, new ItemStack(Items.GOLD_INGOT));
        a.save(first);
        b.save(last);
        int x = 400, z = 400;   // the void between the main island and the outer islands
        q.add(new com.ideomancer.ideomod.block.portal.ScatterQueue.Waiting(x, z, origin, 0, first));
        q.add(new com.ideomancer.ideomod.block.portal.ScatterQueue.Waiting(x, z, origin, com.ideomancer.ideomod.block.portal.ScatterQueue.TRIES - 1, last));
        // The void spot and where they went in are running (forced, as round a player): the list's
        // once-a-second check finds them.
        end.setChunkForced(x >> 4, z >> 4, true);
        end.setChunkForced(0, 0, true);
        helper.runAfterDelay(100, () -> {
            end.setChunkForced(x >> 4, z >> 4, false);
            end.setChunkForced(0, 0, false);
            if (end.getEntity(a.getUUID()) != null) { helper.fail("an item landed in the void"); return; }
            var again = q.all().stream().filter(w -> w.entity().getUUID("UUID").equals(a.getUUID())).findFirst();
            if (again.isEmpty() || again.get().tries() != 1) { helper.fail("the item thrown into the void was not given another spot: " + again); return; }
            net.minecraft.world.entity.Entity back = end.getEntity(b.getUUID());
            // Where it came back out across the ground; it falls from there, as a dropped item does.
            if (back == null || Math.abs(back.getBlockX() - origin.getX()) > 3 || Math.abs(back.getBlockZ() - origin.getZ()) > 3) {
                helper.fail("after its last try the item did not come back where it went in: " + (back == null ? "missing" : back.blockPosition()));
                return;
            }
            back.discard();
            helper.succeed();   // the emerald's retry is left waiting: it is far off
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "portal_throws")
    public static void unlinkedPortalThrowsAreRandom(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(2, 2, 2));
        int min = com.ideomancer.ideomod.config.IdeomodConfig.getScatterDistanceMin();
        int max = com.ideomancer.ideomod.config.IdeomodConfig.getScatterDistanceMax();
        java.util.Set<BlockPos> spots = new java.util.HashSet<>();
        java.util.Set<Integer> quarters = new java.util.HashSet<>();
        double near = Double.MAX_VALUE, far = 0;
        for (int i = 0; i < 24; i++) {
            BlockPos t = com.ideomancer.ideomod.block.portal.OddstonePortalBlock.findScatterTarget(level, from);
            if (t == null) { helper.fail("throw " + i + " found no landing spot"); return; }
            double dx = t.getX() - from.getX(), dz = t.getZ() - from.getZ(), d = Math.sqrt(dx * dx + dz * dz);
            if (d < min - 2 || d > max + 2) { helper.fail("throw " + i + " landed " + (int) d + " blocks away: " + t); return; }
            near = Math.min(near, d); far = Math.max(far, d);
            spots.add(t);
            quarters.add((dx >= 0 ? 1 : 0) + (dz >= 0 ? 2 : 0));
        }
        if (spots.size() < 24) helper.fail("only " + spots.size() + " different landing spots in 24 throws");
        else if (quarters.size() < 3) helper.fail("throws went into only " + quarters.size() + " compass quarters");
        else if (far - near < (max - min) / 3.0) helper.fail("distances only spread from " + (int) near + " to " + (int) far);
        else helper.succeed();
    }

    /**
     * In the Nether an unlinked throw lands at a random place to stand under the roof (solid floor,
     * two blocks of air), not on the bedrock roof every time, and at varying heights.
     */
    // Own batch: these generate far-off chunks, and kept apart they leave the other tests' layout as it was.
    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "portal_throws")
    public static void netherThrowsLandUnderTheRoof(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether == null) { helper.fail("no Nether on this server"); return; }
        BlockPos from = new BlockPos(0, 64, 0);
        int roofY = nether.getMinBuildHeight() + nether.dimensionType().logicalHeight();
        int under = 0;
        java.util.Set<Integer> heights = new java.util.HashSet<>();
        for (int i = 0; i < 12; i++) {
            BlockPos t = com.ideomancer.ideomod.block.portal.OddstonePortalBlock.findScatterTarget(nether, from);
            if (t == null) { helper.fail("Nether throw " + i + " found no landing spot"); return; }
            if (t.getY() >= roofY) continue; // the roof: allowed only as a fallback
            BlockPos below = t.below();
            if (!nether.getBlockState(t).isAir() || !nether.getBlockState(t.above()).isAir()
                    || !nether.getBlockState(below).isFaceSturdy(nether, below, Direction.UP)) {
                helper.fail("Nether throw " + i + " landed where nobody can stand: " + t);
                return;
            }
            under++;
            heights.add(t.getY());
        }
        if (under < 10) helper.fail("only " + under + " of 12 Nether throws landed under the roof");
        else if (heights.size() < 3) helper.fail("Nether throws all landed at " + heights.size() + " height(s): " + heights);
        else helper.succeed();
    }

    /** A ring of plain Oddstone does not form a portal. */
    @GameTest(template = EMPTY, batch = "portals")
    public static void plainOddstoneRingDoesNotLight(GameTestHelper helper) {
        buildPortalRing(helper, ModBlocks.ODDSTONE.get(), Blocks.GOLD_BLOCK);
        if (lightPortal(helper, 2, 1, 3)
                || helper.getBlockState(new BlockPos(3, 3, 3)).is(ModBlocks.ODDSTONE_PORTAL.get())) {
            helper.fail("a plain Oddstone ring lit; frames should need Cobbled Oddstone", new BlockPos(3, 3, 3));
        } else {
            helper.succeed();
        }
    }

    /**
     * Every crafting and smelting recipe of this mod that belongs in the recipe book has an unlock
     * advancement (recipes/<name>) whose reward is that recipe, so it appears in the book.
     */
    @GameTest(template = EMPTY)
    public static void everyBookRecipeHasAnUnlock(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (net.minecraft.world.item.crafting.Recipe<?> recipe : server.getRecipeManager().getRecipes()) {
            net.minecraft.resources.ResourceLocation id = recipe.getId();
            if (!id.getNamespace().equals(Ideomod.MOD_ID) || recipe.isSpecial()) continue;
            var type = recipe.getType();
            if (type != net.minecraft.world.item.crafting.RecipeType.CRAFTING
                    && type != net.minecraft.world.item.crafting.RecipeType.SMELTING) continue;
            var adv = server.getAdvancements().getAdvancement(
                    new net.minecraft.resources.ResourceLocation(Ideomod.MOD_ID, "recipes/" + id.getPath()));
            if (adv == null || !java.util.Arrays.asList(adv.getRewards().getRecipes()).contains(id)) {
                missing.add(id.getPath());
            }
        }
        if (missing.isEmpty()) helper.succeed();
        else helper.fail("recipes with no recipe-book unlock: " + missing);
    }

    // ========================================================================
    // MACHINE SEAT
    // ========================================================================

    private static void placeSeat(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        ((com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(pos)).setItem(0, new ItemStack(Items.OAK_BOAT));
    }

    /**
     * Sits a stand-in player in the Seat at pos, facing the given way. Its aiStep does nothing:
     * a rider is ticked by its seat even after the test is over, and helper.makeMockPlayer()
     * would then pick up items from the tests around it (it took the diamond arriving through
     * a neighbouring portal test). It also keeps the keys set below from fading each tick.
     */
    private static Player sitIn(GameTestHelper helper, BlockPos pos, Direction facing) {
        Player player = new Player(helper.getLevel(), BlockPos.ZERO, 0.0f,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "seat-test")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return true; }
            @Override public void aiStep() {}
        };
        player.setYRot(facing.toYRot());
        var seat = com.ideomancer.ideomod.block.machine.MachineSeatEntity.create(helper.getLevel(), helper.absolutePos(pos));
        helper.getLevel().addFreshEntity(seat);
        if (!player.startRiding(seat)) helper.fail("the player could not sit in the Seat", pos);
        return player;
    }

    /** Redstone lamps on the four sides and under the Seat. */
    private static void lampsAround(GameTestHelper helper, BlockPos seat) {
        for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
            helper.setBlock(seat.relative(d), Blocks.REDSTONE_LAMP);
        }
    }

    private static boolean lit(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT);
    }

    /** Any boat or raft makes a Machine Seat; a chest boat does not. */
    @GameTest(template = EMPTY)
    public static void boatMakesAMachineSeat(GameTestHelper helper) {
        BlockPos a = new BlockPos(1, 2, 3), b = new BlockPos(3, 2, 3), c = new BlockPos(5, 2, 3);
        helper.setBlock(a, ModBlocks.MACHINE_BLOCK.get());
        helper.setBlock(b, ModBlocks.MACHINE_BLOCK.get());
        helper.setBlock(c, ModBlocks.MACHINE_BLOCK.get());
        ((com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(a)).setItem(0, new ItemStack(Items.SPRUCE_BOAT));
        ((com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(b)).setItem(0, new ItemStack(Items.BAMBOO_RAFT));
        ((com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity) helper.getBlockEntity(c)).setItem(0, new ItemStack(Items.OAK_CHEST_BOAT));
        if (!helper.getBlockState(a).is(ModBlocks.MACHINE_SEAT.get())) helper.fail("a boat did not make a Machine Seat", a);
        else if (!helper.getBlockState(b).is(ModBlocks.MACHINE_SEAT.get())) helper.fail("a raft did not make a Machine Seat", b);
        else if (helper.getBlockState(c).is(ModBlocks.MACHINE_SEAT.get())) helper.fail("a chest boat made a Machine Seat", c);
        else helper.succeed();
    }

    /** Facing north: forward pulses the north face, left the west face, jump the bottom; nothing else lights. */
    @GameTest(template = EMPTY)
    public static void seatKeysPulseTheFacesTheyPointTo(GameTestHelper helper) {
        BlockPos seat = new BlockPos(3, 2, 3);
        placeSeat(helper, seat);
        lampsAround(helper, seat);
        Player player = sitIn(helper, seat, Direction.NORTH);
        player.zza = 1.0f;
        helper.runAfterDelay(3, () -> {
            if (!lit(helper, seat.north())) { helper.fail("forward did not pulse the north face", seat.north()); return; }
            for (Direction d : new Direction[]{Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
                if (lit(helper, seat.relative(d))) { helper.fail("forward also lit the " + d + " face", seat.relative(d)); return; }
            }
            player.zza = 0.0f;
            player.xxa = 1.0f; // strafe left
            player.setJumping(true);
        });
        helper.runAfterDelay(7, () -> {
            if (!lit(helper, seat.west())) helper.fail("left did not pulse the west face (left of north)", seat.west());
            else if (!lit(helper, seat.below())) helper.fail("jump did not pulse the bottom face", seat.below());
            else if (lit(helper, seat.east())) helper.fail("left lit the east face", seat.east());
            else helper.succeed();
        });
    }

    /** A held key repeats its pulse every repeat_interval (10) ticks; let go, it stops. */
    @GameTest(template = EMPTY, timeoutTicks = 80)
    public static void seatHeldKeyRepeats(GameTestHelper helper) {
        BlockPos seat = new BlockPos(3, 2, 3);
        placeSeat(helper, seat);
        lampsAround(helper, seat);
        Player player = sitIn(helper, seat, Direction.EAST);
        player.zza = 1.0f;
        int[] rises = {0};
        boolean[] was = {false};
        helper.onEachTick(() -> {
            boolean now = lit(helper, seat.east());
            if (now && !was[0]) rises[0]++;
            was[0] = now;
        });
        helper.runAfterDelay(30, () -> player.zza = 0.0f);
        helper.runAfterDelay(60, () -> {
            if (rises[0] == 3) helper.succeed();
            else helper.fail("expected 3 pulses from holding forward for 30 ticks, saw " + rises[0], seat.east());
        });
    }

    /** A piston carries the Seat and the rider with it. */
    @GameTest(template = EMPTY)
    public static void seatCarriesItsRider(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        placeSeat(helper, from);
        Player player = sitIn(helper, from, Direction.NORTH);
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(12, () -> {
            if (!helper.getBlockState(to).is(ModBlocks.MACHINE_SEAT.get())) { helper.fail("the Seat did not move", to); return; }
            if (!(player.getVehicle() instanceof com.ideomancer.ideomod.block.machine.MachineSeatEntity seat)) { helper.fail("the rider fell out of the Seat", to); return; }
            if (!seat.getAnchor().equals(helper.absolutePos(to))) helper.fail("the seat did not follow the block: anchor " + seat.getAnchor(), to);
            else if (Math.abs(seat.getY() - (helper.absolutePos(to).getY() + com.ideomancer.ideomod.block.machine.MachineSeatEntity.SEAT_HEIGHT)) > 0.01) helper.fail("the seat is not on the block: y " + seat.getY(), to);
            else helper.succeed();
        });
    }

    /** Breaking the Seat puts the rider off and removes the seat. */
    @GameTest(template = EMPTY)
    public static void brokenSeatPutsTheRiderOff(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 3);
        placeSeat(helper, pos);
        Player player = sitIn(helper, pos, Direction.NORTH);
        var seat = player.getVehicle();
        helper.runAfterDelay(2, () -> helper.destroyBlock(pos));
        helper.runAfterDelay(4, () -> {
            if (player.isPassenger()) helper.fail("the rider is still sitting", pos);
            else if (seat == null || !seat.isRemoved()) helper.fail("the seat entity was not removed", pos);
            else helper.succeed();
        });
    }

    /** Getting off (sneak) steps out beside the Seat, forward first, like out of a boat; with every side blocked, inside. */
    @GameTest(template = EMPTY)
    public static void seatRiderStepsOutForward(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 2, 2), boxed = new BlockPos(3, 2, 5);
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) helper.setBlock(x, 1, z, Blocks.STONE);
        placeSeat(helper, pos);
        placeSeat(helper, boxed);
        for (Direction d : Direction.Plane.HORIZONTAL) helper.setBlock(boxed.relative(d), Blocks.STONE);
        Player free = sitIn(helper, pos, Direction.NORTH);
        Player stuck = sitIn(helper, boxed, Direction.NORTH);
        helper.runAfterDelay(2, () -> {
            free.stopRiding();
            stuck.stopRiding();
            BlockPos expect = helper.absolutePos(pos.north());
            BlockPos stuckAt = helper.absolutePos(boxed);
            if (free.isPassenger() || stuck.isPassenger()) helper.fail("a rider is still sitting", pos);
            else if (!free.blockPosition().equals(expect)) helper.fail("the rider got off at " + free.blockPosition() + ", expected one block forward at " + expect, pos);
            else if (!stuck.blockPosition().equals(stuckAt)) helper.fail("a boxed-in rider got off at " + stuck.blockPosition() + ", expected inside the Seat", boxed);
            else helper.succeed();
        });
    }

    // ==================== Live find 2026-11-23: an open chest beside a moving pipe line ====================

    /**
     * The Ideomancer's rig: a sticky piston lifts and lowers a row of Machine Pipes; at the top the
     * row sits between two chests. With a player looking into the chest beside the pipe on the
     * piston, the piston stayed up and the row stopped. That turned out to be vanilla: the chests
     * were Trapped Chests, which give a signal while open, and a piston with a signal stays out.
     * This holds the other half: beside an ordinary chest each short pulse must still bring the
     * row back down, chest open or not.
     */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void pipeRowKeepsMovingBesideAnOpenChest(GameTestHelper helper) {
        BlockPos piston = new BlockPos(1, 1, 5);
        BlockPos power = new BlockPos(2, 1, 5);
        helper.setBlock(piston, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(1, 2, z), ModBlocks.MACHINE_PIPE.get());
        BlockPos chestPos = new BlockPos(1, 3, 6);
        helper.setBlock(chestPos, Blocks.CHEST);
        helper.setBlock(new BlockPos(1, 3, 0), Blocks.CHEST);

        // a 2-tick pulse every 10 ticks, as a Machine Engine gives
        int[] pulses = {5, 15, 25, 45, 55, 65};
        for (int t : pulses) {
            helper.runAfterDelay(t, () -> helper.setBlock(power, Blocks.REDSTONE_BLOCK));
            helper.runAfterDelay(t + 2, () -> helper.setBlock(power, Blocks.AIR));
        }
        String[] problem = {null};
        Runnable rowIsDown = () -> {
            for (int z = 1; z <= 5; z++) {
                if (!helper.getBlockState(new BlockPos(1, 2, z)).is(ModBlocks.MACHINE_PIPE.get()) && problem[0] == null) {
                    problem[0] = "at tick " + helper.getTick() + " the pipe row was not back down: z=" + z + " holds "
                            + helper.getBlockState(new BlockPos(1, 2, z)).getBlock() + ", above it "
                            + helper.getBlockState(new BlockPos(1, 3, z)).getBlock() + ", piston "
                            + helper.getBlockState(piston);
                }
            }
        };
        helper.runAfterDelay(34, rowIsDown);          // three pulses with the chest shut
        // The chest is opened directly, and again every 4 ticks. Forge 1.20.1 cannot put a stand-in
        // server player into a test world (its own join code needs a live network connection and
        // throws without one), so nobody is "looking" and the game shuts the chest 5 ticks after
        // each opening. The 1.21.1 line's test has a player hold it open.
        net.minecraft.world.entity.player.Player opener = helper.makeMockPlayer();
        for (int t = 36; t <= 72; t += 4) {
            helper.runAfterDelay(t, () -> {
                if (helper.getBlockEntity(chestPos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                    chest.startOpen(opener);
                } else if (problem[0] == null) {
                    problem[0] = "no chest block entity";
                }
            });
        }
        helper.runAfterDelay(37, () -> {
            if (net.minecraft.world.level.block.entity.ChestBlockEntity.getOpenCount(helper.getLevel(), helper.absolutePos(chestPos)) < 1
                    && problem[0] == null) problem[0] = "the chest did not open";
        });
        helper.runAfterDelay(74, rowIsDown);          // three pulses with the chest open
        helper.runAfterDelay(76, () -> {
            if (problem[0] != null) helper.fail(problem[0]);
            else helper.succeed();
        });
    }

    // ==================== Repulser / Attractor do not conduct redstone (2026-11-23) ====================

    /**
     * A lever on top of a Repulser powers the Repulser strongly, as an Engine or repeater does. An
     * Attractor beside it must stay unpowered: these two no longer pass power through themselves
     * (the Ideomancer, 2026-11-23; before, an Engine on a Repulser also fired the Attractor next
     * to it). The same the other way round.
     */
    @GameTest(template = EMPTY)
    public static void rangedPistonsDoNotPassPowerOn(GameTestHelper helper) {
        BlockPos repulser = new BlockPos(1, 1, 2), besideRepulser = new BlockPos(2, 1, 2);
        BlockPos attractor = new BlockPos(4, 1, 4), besideAttractor = new BlockPos(5, 1, 4);
        helper.setBlock(repulser, ModBlocks.ODDSTONE_REPULSER.get());
        helper.setBlock(besideRepulser, ModBlocks.ODDSTONE_ATTRACTOR.get());
        helper.setBlock(attractor, ModBlocks.ODDSTONE_ATTRACTOR.get());
        helper.setBlock(besideAttractor, ModBlocks.ODDSTONE_REPULSER.get());
        helper.setBlock(repulser.above(), Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        helper.setBlock(attractor.above(), Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        helper.runAfterDelay(2, () -> {
            helper.pullLever(repulser.above());
            helper.pullLever(attractor.above());
        });
        helper.runAfterDelay(6, () -> {
            net.minecraft.world.level.block.state.properties.BooleanProperty powered =
                    com.ideomancer.ideomod.block.piston.AbstractRangedPistonBlock.POWERED;
            if (!helper.getBlockState(repulser).getValue(powered)) { helper.fail("the lever did not power the Repulser under it", repulser); return; }
            if (!helper.getBlockState(attractor).getValue(powered)) { helper.fail("the lever did not power the Attractor under it", attractor); return; }
            if (helper.getBlockState(besideRepulser).getValue(powered)) { helper.fail("power passed through the Repulser to the Attractor beside it", besideRepulser); return; }
            if (helper.getBlockState(besideAttractor).getValue(powered)) { helper.fail("power passed through the Attractor to the Repulser beside it", besideAttractor); return; }
            helper.succeed();
        });
    }

    /**
     * Empty frames do not pass redstone power on: a lever on top of an empty Iron Frame or an empty
     * Copper Frame leaves the lamp beside it dark. A framed block with nothing inside it is just a
     * frame: it turns into the plain frame (and so passes none either). A framed block holding
     * stone does pass power, as stone would, and stays a framed block.
     */
    @GameTest(template = EMPTY)
    public static void emptyFramesDoNotPassPowerOn(GameTestHelper helper) {
        Block[] carriers = {ModBlocks.IRON_FRAME.get(), ModBlocks.COPPER_FRAME.get(), ModBlocks.IRON_FRAMED_BLOCK.get(), ModBlocks.IRON_FRAMED_BLOCK.get()};
        String[] names = {"an empty Iron Frame", "an empty Copper Frame", "an empty Iron Framed Block", "an Iron Framed Block holding stone"};
        boolean[] shouldLight = {false, false, false, true};
        for (int i = 0; i < carriers.length; i++) {
            BlockPos at = i == 3 ? new BlockPos(4, 1, 1) : new BlockPos(1, 1, 1 + i * 2);
            helper.setBlock(at, carriers[i]);
            if (i == 3 && helper.getBlockEntity(at) instanceof FramedBlockEntity fbe) {
                net.minecraft.nbt.CompoundTag tag = fbe.saveWithoutMetadata();
                tag.putString("InnerBlock", "minecraft:stone");
                fbe.load(tag);
            }
            helper.setBlock(at.east(), Blocks.REDSTONE_LAMP);
            helper.setBlock(at.above(), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        }
        helper.runAfterDelay(2, () -> {
            for (int i = 0; i < carriers.length; i++) {
                BlockPos at = i == 3 ? new BlockPos(4, 1, 1) : new BlockPos(1, 1, 1 + i * 2);
                if (helper.getBlockState(at.above()).is(Blocks.LEVER)) helper.pullLever(at.above());
            }
        });
        helper.runAfterDelay(8, () -> {
            for (int i = 0; i < carriers.length; i++) {
                BlockPos at = i == 3 ? new BlockPos(4, 1, 1) : new BlockPos(1, 1, 1 + i * 2);
                if (!helper.getBlockState(at.above()).is(Blocks.LEVER)) { helper.fail("the lever did not stay on " + names[i], at); return; }
                // A framed block with nothing inside is just a frame: it becomes one.
                if (i == 2 && !helper.getBlockState(at).is(ModBlocks.IRON_FRAME.get())) {
                    helper.fail("an empty Iron Framed Block stayed " + helper.getBlockState(at).getBlock() + ", not a plain Iron Frame", at);
                    return;
                }
                if (i == 3 && !helper.getBlockState(at).is(ModBlocks.IRON_FRAMED_BLOCK.get())) {
                    helper.fail("the framed block holding stone became " + helper.getBlockState(at).getBlock(), at);
                    return;
                }
                boolean lit = helper.getBlockState(at.east()).getValue(RedstoneLampBlock.LIT);
                if (lit != shouldLight[i]) {
                    helper.fail("a lever on " + names[i] + (lit ? " lit" : " did not light") + " the lamp beside it", at);
                    return;
                }
            }
            helper.succeed();
        });
    }

    // ==================== Pipes pass items while an Engine keeps moving them (2026-11-23) ====================

    /**
     * The Ideomancer's rig: an Engine pulses a sticky piston that lifts and lowers a row of Machine
     * Pipes. An item put in at one end must still travel the row and drop into the chest at the
     * other end. It did not at pulse interval 5, and at 10 it travelled but never reached the chest:
     * each landing restarted the pipe's full wait.
     */
    private static void movingPipeRowDelivers(GameTestHelper helper, int interval, boolean chestAtRestLevel) {
        BlockPos engine = new BlockPos(1, 1, 5);
        helper.setBlock(new BlockPos(1, 2, 5), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(1, 3, z), ModBlocks.MACHINE_PIPE.get());
        BlockPos chestPos = new BlockPos(1, chestAtRestLevel ? 3 : 4, 0);
        helper.setBlock(chestPos, Blocks.CHEST);
        helper.setBlock(engine, ModBlocks.MACHINE_ENGINE.get());
        if (!(helper.getBlockEntity(engine) instanceof com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity engineBE)) {
            helper.fail("no engine block entity", engine); return;
        }
        engineBE.setFuelItem(new ItemStack(Items.COAL, 8));
        engineBE.setPulseInterval(interval);
        if (!(helper.getBlockEntity(new BlockPos(1, 3, 5)) instanceof com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity first)) {
            helper.fail("no pipe block entity"); return;
        }
        first.setTransitItem(new ItemStack(Items.COBBLESTONE));
        first.onItemReceived(Direction.SOUTH);             // came in from the south, so it heads north
        helper.runAfterDelay(2, () -> helper.setBlock(new BlockPos(2, 1, 5), Blocks.REDSTONE_BLOCK));   // switch the Engine on
        helper.runAfterDelay(380, () -> {
            int inChest = 0;
            if (helper.getBlockEntity(chestPos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.COBBLESTONE)) inChest += chest.getItem(i).getCount();
            }
            if (inChest == 1) { helper.succeed(); return; }
            StringBuilder where = new StringBuilder();
            for (int y = 3; y <= 4; y++) for (int z = 1; z <= 5; z++) {
                if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, y, z))) instanceof com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity pipe && pipe.hasTransitItem()) {
                    where.append(" pipe z=").append(z).append(" y=").append(y);
                }
            }
            helper.fail("interval " + interval + ": after 380 ticks the chest holds " + inChest + " cobblestone; item is in" + (where.length() == 0 ? " no pipe at rest" : where));
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "movingpipes")
    public static void movingPipeRowDeliversAtInterval5(GameTestHelper helper) { movingPipeRowDelivers(helper, 5, true); }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "movingpipes")
    public static void movingPipeRowDeliversAtInterval10(GameTestHelper helper) { movingPipeRowDelivers(helper, 10, true); }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "movingpipes")
    public static void movingPipeRowDeliversUpTopAtInterval5(GameTestHelper helper) { movingPipeRowDelivers(helper, 5, false); }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "movingpipes")
    public static void movingPipeRowDeliversUpTopAtInterval10(GameTestHelper helper) { movingPipeRowDelivers(helper, 10, false); }

    /**
     * The fault the post-move wait was first added beside (2026-03-15): pipes pushed back and forth
     * spat out and duplicated their items. Eight items go into a row an Engine keeps moving at
     * interval 5; afterwards there are still exactly eight, in the chest and the pipes together,
     * and none lying on the ground.
     */
    @GameTest(template = EMPTY, timeoutTicks = 700, batch = "movingpipes")
    public static void movingPipeRowNeitherLosesNorDuplicatesItems(GameTestHelper helper) {
        BlockPos engine = new BlockPos(1, 1, 5);
        helper.setBlock(new BlockPos(1, 2, 5), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(1, 3, z), ModBlocks.MACHINE_PIPE.get());
        BlockPos chestPos = new BlockPos(1, 3, 0);
        helper.setBlock(chestPos, Blocks.CHEST);
        helper.setBlock(engine, ModBlocks.MACHINE_ENGINE.get());
        if (!(helper.getBlockEntity(engine) instanceof com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity engineBE)) {
            helper.fail("no engine block entity", engine); return;
        }
        engineBE.setFuelItem(new ItemStack(Items.COAL, 8));
        engineBE.setPulseInterval(5);
        if (!(helper.getBlockEntity(new BlockPos(1, 3, 5)) instanceof com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity first)) {
            helper.fail("no pipe block entity"); return;
        }
        first.setTransitItem(new ItemStack(Items.COBBLESTONE, 8));
        first.onItemReceived(Direction.SOUTH);
        helper.runAfterDelay(2, () -> helper.setBlock(new BlockPos(2, 1, 5), Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(640, () -> helper.setBlock(new BlockPos(2, 1, 5), Blocks.AIR));     // stop, let the row come to rest
        helper.runAfterDelay(680, () -> {
            int inChest = 0, inPipes = 0;
            if (helper.getBlockEntity(chestPos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.COBBLESTONE)) inChest += chest.getItem(i).getCount();
            }
            for (int y = 3; y <= 4; y++) for (int z = 1; z <= 5; z++) {
                if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, y, z))) instanceof com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity pipe
                        && pipe.getTransitItem().is(Items.COBBLESTONE)) {
                    inPipes += pipe.getTransitItem().getCount();
                }
            }
            int onGround = 0;
            for (net.minecraft.world.entity.item.ItemEntity item : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(0, 0, 0))).expandTowards(8, 6, 8))) {
                if (item.getItem().is(Items.COBBLESTONE)) onGround += item.getItem().getCount();
            }
            if (inChest + inPipes == 8 && onGround == 0) helper.succeed();
            else helper.fail("8 cobblestone went in; now " + inChest + " in the chest, " + inPipes + " in pipes, " + onGround + " on the ground");
        });
    }

    // ==================== Fluid Pipes pass fluid while an Engine keeps moving them (2026-11-25) ====================

    /**
     * The moving-pipe rig above with Fluid Pipes: an Engine at interval 5 pulses a sticky piston that
     * lifts and lowers a row of them. Water put in at one end must still travel the row and fill a
     * cauldron past the other end (there is one at each height the row rests at). It never left the
     * first pipe: each landing restarted the pipe's full wait, as the item pipe's did.
     */
    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "movingpipes")
    public static void movingFluidPipeRowPassesWaterAlong(GameTestHelper helper) {
        BlockPos engine = new BlockPos(1, 1, 5);
        helper.setBlock(new BlockPos(1, 2, 5), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(1, 3, z), ModBlocks.MACHINE_FLUID_PIPE.get());
        BlockPos[] cauldrons = {new BlockPos(1, 3, 0), new BlockPos(1, 4, 0)};
        for (BlockPos c : cauldrons) helper.setBlock(c, Blocks.CAULDRON);
        helper.setBlock(engine, ModBlocks.MACHINE_ENGINE.get());
        if (!(helper.getBlockEntity(engine) instanceof com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity engineBE)) {
            helper.fail("no engine block entity", engine); return;
        }
        engineBE.setFuelItem(new ItemStack(Items.COAL, 8));
        engineBE.setPulseInterval(5);
        if (!(helper.getBlockEntity(new BlockPos(1, 3, 5)) instanceof MachineFluidPipeBlockEntity first)) {
            helper.fail("no fluid pipe block entity"); return;
        }
        first.setFluidType(FluidType.WATER);
        first.onFluidReceived(Direction.SOUTH);            // came in from the south, so it heads north
        helper.runAfterDelay(2, () -> helper.setBlock(new BlockPos(2, 1, 5), Blocks.REDSTONE_BLOCK));   // switch the Engine on
        helper.runAfterDelay(250, () -> {
            int full = 0;
            for (BlockPos c : cauldrons) if (helper.getBlockState(c).is(Blocks.WATER_CAULDRON)) full++;
            StringBuilder where = new StringBuilder();
            int pipesSeen = 0;
            for (int y = 3; y <= 4; y++) for (int z = 1; z <= 5; z++) {
                if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, y, z))) instanceof MachineFluidPipeBlockEntity pipe) {
                    pipesSeen++;
                    if (pipe.hasFluid()) where.append(" pipe z=").append(z).append(" y=").append(y);
                }
            }
            if (full == 1 && where.length() == 0) { helper.succeed(); return; }
            helper.fail("after 250 ticks " + full + " cauldron(s) hold water; water is in"
                    + (where.length() == 0 ? " no pipe at rest (" + pipesSeen + " pipes at rest)" : where));
        });
    }

    // ==================== Framed blocks a piston sets down pass redstone at once (2026-11-25) ====================

    /**
     * A powered repeater faces a one-block gap with a lamp on the far side. A piston pushes an Iron
     * Framed Block holding stone into the gap and the lamp lights, as it does in the second lane,
     * where the pushed block is plain stone. The lamp stayed dark: a piston sets the block down and
     * tells its neighbours before the inner block is back, so they saw an empty framed block (which
     * passes no power), and nothing told them again.
     */
    @GameTest(template = EMPTY)
    public static void pushedFramedStonePassesPowerOn(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        // lane 0: framed stone, pushed north into its gap; lane 1: plain stone, pushed south into its gap
        BlockPos[] gap = {new BlockPos(2, 1, 1), new BlockPos(5, 1, 5)};
        Direction[] push = {Direction.NORTH, Direction.SOUTH};
        String[] names = {"an Iron Framed Block holding stone", "plain stone"};
        for (int i = 0; i < 2; i++) {
            // a repeater puts out away from its facing: this one into the gap east of it
            helper.setBlock(gap[i].west(), Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST));
            helper.setBlock(gap[i].west(2), Blocks.REDSTONE_BLOCK);
            helper.setBlock(gap[i].east(), Blocks.REDSTONE_LAMP);
            BlockPos start = gap[i].relative(push[i].getOpposite());
            helper.setBlock(start.relative(push[i].getOpposite()), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, push[i]));
            if (i == 0) {
                helper.setBlock(start, ModBlocks.IRON_FRAMED_BLOCK.get());
                if (!(helper.getBlockEntity(start) instanceof FramedBlockEntity fbe)) { helper.fail("no framed block entity", start); return; }
                fbe.setInnerBlock(new ResourceLocation("minecraft", "stone"));   // in the placing tick: an empty one becomes a plain frame
            } else {
                helper.setBlock(start, Blocks.STONE);
            }
        }
        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < 2; i++) {
                if (!helper.getBlockState(gap[i].west()).getValue(RepeaterBlock.POWERED)) { helper.fail("the repeater is not on", gap[i].west()); return; }
                if (helper.getBlockState(gap[i].east()).getValue(RedstoneLampBlock.LIT)) { helper.fail("the lamp is lit with nothing in the gap", gap[i].east()); return; }
                helper.setBlock(gap[i].relative(push[i].getOpposite(), 3), Blocks.REDSTONE_BLOCK);   // behind the piston: it pushes
            }
        });
        helper.runAfterDelay(14, () -> {
            for (int i = 0; i < 2; i++) {
                Block expected = i == 0 ? ModBlocks.IRON_FRAMED_BLOCK.get() : Blocks.STONE;
                if (!helper.getBlockState(gap[i]).is(expected)) {
                    helper.fail(names[i] + " was not pushed into the gap (there: " + helper.getBlockState(gap[i]).getBlock() + ")", gap[i]); return;
                }
            }
            if (!(helper.getBlockEntity(gap[0]) instanceof FramedBlockEntity fbe) || !fbe.hasInnerBlock() || fbe.getInnerBlock() != Blocks.STONE) {
                helper.fail("the framed block did not keep its stone through the move", gap[0]); return;
            }
            for (int i = 1; i >= 0; i--) {     // the plain stone lane first: if that one is dark the rig is wrong
                if (!helper.getBlockState(gap[i].east()).getValue(RedstoneLampBlock.LIT)) {
                    helper.fail("the lamp behind " + names[i] + " pushed into the gap did not light", gap[i].east()); return;
                }
            }
            helper.succeed();
        });
    }

    /**
     * A piston pushes an Iron Framed Block holding a redstone block next to a lamp, and the lamp
     * lights. (The same fault: the lamp was told while the block's inner block was not back yet.)
     *
     *   [lamp]
     *   [landing spot] <- [framed redstone] <- [stone] <- [piston]     the stone keeps the redstone off the piston
     */
    @GameTest(template = EMPTY)
    public static void pushedFramedRedstoneBlockLightsLampBesideIt(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        BlockPos landing = new BlockPos(2, 1, 1);
        BlockPos lamp = landing.east();
        BlockPos start = landing.south();
        BlockPos piston = start.south(2);
        helper.setBlock(lamp, Blocks.REDSTONE_LAMP);
        helper.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.NORTH));
        helper.setBlock(start.south(), Blocks.STONE);
        helper.setBlock(start, ModBlocks.IRON_FRAMED_BLOCK.get());
        if (!(helper.getBlockEntity(start) instanceof FramedBlockEntity placed)) { helper.fail("no framed block entity", start); return; }
        placed.setInnerBlock(new ResourceLocation("minecraft", "redstone_block"));   // in the placing tick: an empty one becomes a plain frame
        helper.runAfterDelay(5, () -> {
            if (!helper.getBlockState(start).is(ModBlocks.IRON_FRAMED_BLOCK.get())) { helper.fail("the piston pushed before it was switched on", start); return; }
            if (helper.getBlockState(lamp).getValue(RedstoneLampBlock.LIT)) { helper.fail("the lamp is lit before the push", lamp); return; }
            helper.setBlock(piston.south(), Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(14, () -> {
            if (!(helper.getBlockEntity(landing) instanceof FramedBlockEntity fbe) || !fbe.hasInnerBlock() || fbe.getInnerBlock() != Blocks.REDSTONE_BLOCK) {
                helper.fail("the framed redstone block was not pushed beside the lamp (there: " + helper.getBlockState(landing).getBlock() + ")", landing); return;
            }
            if (!helper.getBlockState(lamp).getValue(RedstoneLampBlock.LIT)) {
                helper.fail("the lamp beside a framed redstone block a piston pushed there did not light", lamp); return;
            }
            helper.succeed();
        });
    }

    // ==================== Audit (2026-11-23, with the 1.21.1 port): parts that had no test ====================

    /**
     * A Furnace Array forms, names its furnace's screen and marks it enhanced, smelts faster than a
     * plain furnace, and lets go when the frame is broken. Nothing tested any of this before the 1.21.1 port's audit.
     */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public static void furnaceArrayFormsNamesAndSpeedsItsFurnace(GameTestHelper helper) {
        BlockPos furnacePos = new BlockPos(3, 2, 3);
        BlockPos front = new BlockPos(3, 2, 2);                       // a furnace faces north by default
        for (int x = 2; x <= 4; x++) for (int y = 1; y <= 3; y++) for (int z = 2; z <= 4; z++) {
            BlockPos at = new BlockPos(x, y, z);
            if (at.equals(furnacePos) || at.equals(front)) continue;
            helper.setBlock(at, Blocks.STONE_BRICKS);
        }
        helper.setBlock(furnacePos, Blocks.FURNACE);
        // a plain furnace beside the test area's edge, to compare speed against
        BlockPos plainPos = new BlockPos(0, 1, 0);
        helper.setBlock(plainPos, Blocks.FURNACE);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(furnacePos);
        // the placement event is what tells the structure manager (setBlock alone raises none)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, abs), level.getBlockState(abs.below()), null));
        for (BlockPos p : new BlockPos[]{furnacePos, plainPos}) {
            if (helper.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f) {
                f.setItem(0, new ItemStack(Items.RAW_IRON, 1));
                f.setItem(1, new ItemStack(Items.COAL, 1));
            }
        }
        String[] problem = {null};
        int[] doneAt = {-1, -1};
        helper.runAfterDelay(3, () -> {
            if (!(helper.getBlockEntity(furnacePos) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f)) { problem[0] = "no furnace"; return; }
            if (!f.getPersistentData().getBoolean(com.ideomancer.ideomod.multiblock.effects.FurnaceArrayEffect.NBT_ENHANCED)) problem[0] = "the array did not form (furnace not marked enhanced)";
            else if (f.getCustomName() == null) problem[0] = "the array formed but did not name the furnace's screen";
        });
        for (int t = 100; t <= 230; t += 2) {
            final int tt = t;
            helper.runAfterDelay(t, () -> {
                BlockPos[] both = {furnacePos, plainPos};
                for (int i = 0; i < 2; i++) {
                    if (doneAt[i] < 0 && helper.getBlockEntity(both[i]) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f
                            && f.getItem(2).is(Items.IRON_INGOT)) doneAt[i] = tt;
                }
            });
        }
        helper.runAfterDelay(232, () -> {
            if (problem[0] == null && doneAt[0] < 0) problem[0] = "the array's furnace smelted nothing in 230 ticks";
            if (problem[0] == null && doneAt[1] >= 0 && doneAt[0] >= doneAt[1] - 20)
                problem[0] = "the array's furnace was no faster: done at tick " + doneAt[0] + ", a plain furnace at " + doneAt[1];
            // break the frame: the furnace lets go of its name and mark
            BlockPos broken = new BlockPos(2, 2, 3);
            BlockState was = helper.getBlockState(broken);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    level, helper.absolutePos(broken), was, helper.makeMockPlayer()));
            helper.setBlock(broken, Blocks.AIR);
        });
        helper.runAfterDelay(240, () -> {
            if (problem[0] == null && helper.getBlockEntity(furnacePos) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f) {
                if (f.getPersistentData().getBoolean(com.ideomancer.ideomod.multiblock.effects.FurnaceArrayEffect.NBT_ENHANCED)) problem[0] = "breaking the frame left the furnace marked enhanced";
                else if (f.getCustomName() != null) problem[0] = "breaking the frame left the furnace's screen name";
            }
            if (problem[0] != null) helper.fail(problem[0] + " (array done at " + doneAt[0] + ", plain at " + doneAt[1] + ")");
            else helper.succeed();
        });
    }

    /**
     * Every data file of ours is actually loaded: each recipe, advancement and loot table file has
     * its entry in the game, every block has its loot table, every block that needs a tool is in a
     * mineable tag, and our tags are not empty.
     */
    @GameTest(template = EMPTY)
    public static void everyDataFileIsLoaded(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var resources = server.getResourceManager();
        java.util.List<String> problems = new java.util.ArrayList<>();
        java.util.function.BiFunction<String, ResourceLocation, ResourceLocation> idOf = (folder, file) ->
                new ResourceLocation(file.getNamespace(),
                        file.getPath().substring(folder.length() + 1, file.getPath().length() - ".json".length()));
        java.util.function.Predicate<ResourceLocation> ours = rl -> rl.getNamespace().equals(Ideomod.MOD_ID) && rl.getPath().endsWith(".json");

        int recipes = 0, advancements = 0, lootTables = 0;
        for (ResourceLocation file : resources.listResources("recipes", ours).keySet()) {
            recipes++;
            if (server.getRecipeManager().byKey(idOf.apply("recipes", file)).isEmpty()) problems.add("recipe not loaded: " + file.getPath());
        }
        for (ResourceLocation file : resources.listResources("advancements", ours).keySet()) {
            advancements++;
            if (server.getAdvancements().getAdvancement(idOf.apply("advancements", file)) == null) problems.add("advancement not loaded: " + file.getPath());
        }
        for (ResourceLocation file : resources.listResources("loot_tables", ours).keySet()) {
            lootTables++;
            if (server.getLootData().getLootTable(idOf.apply("loot_tables", file)) == net.minecraft.world.level.storage.loot.LootTable.EMPTY) problems.add("loot table not loaded: " + file.getPath());
        }
        if (recipes == 0) problems.add("no recipe files found at all");
        if (advancements == 0) problems.add("no advancement files found at all");
        if (lootTables == 0) problems.add("no loot table files found at all");

        for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(Ideomod.MOD_ID)) continue;
            ResourceLocation lootId = block.getLootTable();
            if (!lootId.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.EMPTY)
                    && server.getLootData().getLootTable(lootId) == net.minecraft.world.level.storage.loot.LootTable.EMPTY) {
                problems.add("block with no loot table: " + id.getPath());
            }
            BlockState state = block.defaultBlockState();
            if (state.requiresCorrectToolForDrops()
                    && !state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE) && !state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)
                    && !state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL) && !state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_HOE)) {
                problems.add("block needs a tool but is in no mineable tag: " + id.getPath());
            }
        }

        java.util.List<net.minecraft.tags.TagKey<Block>> blockTags = java.util.List.of(
                com.ideomancer.ideomod.registry.ModTags.PORTAL_CORNER_BLOCKS, com.ideomancer.ideomod.registry.ModTags.FRAMEABLE_BLOCKS,
                com.ideomancer.ideomod.registry.ModTags.FURNACE_ARRAY_FRAME, com.ideomancer.ideomod.registry.ModTags.IMMOVABLE_WHEN_FRAMED);
        for (var tag : blockTags) {
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTag(tag).map(net.minecraft.core.HolderSet::size).orElse(0) == 0) problems.add("empty block tag: " + tag.location());
        }
        java.util.List<net.minecraft.tags.TagKey<Item>> itemTags = java.util.List.of(
                com.ideomancer.ideomod.registry.ModTags.Items.PULSER_ITEMS, com.ideomancer.ideomod.registry.ModTags.Items.TRANSMITTER_ITEMS,
                net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation("forge", "nuggets/copper")));
        for (var tag : itemTags) {
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getTag(tag).map(net.minecraft.core.HolderSet::size).orElse(0) == 0) problems.add("empty item tag: " + tag.location());
        }

        if (problems.isEmpty()) helper.succeed();
        else helper.fail(problems.size() + " data problem(s): " + String.join("; ", problems.subList(0, Math.min(12, problems.size()))));
    }

    /**
     * A world built with the Machine Mod keeps its machine contents and seats: its machinemod: names
     * for block entity types and entity types stand for ours (registry aliases). Blocks and items go
     * through Forge's missing-mappings event when a world loads, which a test world never raises.
     */
    @GameTest(template = EMPTY)
    public static void machineModNamesStandForOurs(GameTestHelper helper) {
        String problem = null;
        if (net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.getValue(new ResourceLocation("machinemod", "machine_frame"))
                != com.ideomancer.ideomod.registry.ModBlockEntities.MACHINE_FRAME.get()) problem = "machinemod:machine_frame is not our block entity type";
        else if (net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("machinemod", "machine_seat"))
                != com.ideomancer.ideomod.registry.ModEntities.MACHINE_SEAT.get()) problem = "machinemod:machine_seat is not our seat entity";
        if (problem != null) helper.fail(problem);
        else helper.succeed();
    }

    /** Other mods' pipes and tanks can reach a Fluid Pipe: it offers a fluid handler on every face, a full one holding a bucket's worth. */
    @GameTest(template = EMPTY)
    public static void fluidPipeOffersAFluidHandler(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.MACHINE_FLUID_PIPE.get());
        if (!(helper.getBlockEntity(pos) instanceof MachineFluidPipeBlockEntity pipe)) { helper.fail("no pipe", pos); return; }
        pipe.setFluidType(FluidType.WATER);
        var handler = pipe.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElse(null);
        if (handler == null) { helper.fail("no fluid handler on a Fluid Pipe", pos); return; }
        var held = handler.getFluidInTank(0);
        if (held.getFluid() != net.minecraft.world.level.material.Fluids.WATER || held.getAmount() != 1000) {
            helper.fail("a full water pipe reports " + held.getAmount() + " of " + held.getFluid(), pos); return;
        }
        helper.setBlock(pos.east(), ModBlocks.MACHINE_PIPE.get());
        if (!helper.getBlockEntity(pos.east()).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.UP).isPresent()) {
            helper.fail("no item handler on a Machine Pipe", pos.east()); return;
        }
        helper.succeed();
    }

    // ==================== Machine Seat: one seat per block, and back on it after a save (2026-11-27) ====================

    /**
     * A second player who clicks a carried Seat in the tick it lands gets no seat of their own. The
     * block is down one tick before its seat takes the new position as its anchor, and the click in
     * between used to find no seat there and make a second one for the same block.
     */
    @GameTest(template = EMPTY)
    public static void seatClickedAsItLandsGetsNoSecondSeat(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        placeSeat(helper, from);
        Player rider = sitIn(helper, from, Direction.NORTH);
        Player other = new Player(helper.getLevel(), BlockPos.ZERO, 0.0f,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "seat-test-2")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return true; }
            @Override public void aiStep() {}
        };
        other.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2.0, 3.5)));
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        boolean[] clicked = {false};
        helper.onEachTick(() -> {
            if (clicked[0] || !helper.getBlockState(to).is(ModBlocks.MACHINE_SEAT.get())) return;
            if (!(rider.getVehicle() instanceof com.ideomancer.ideomod.block.machine.MachineSeatEntity seat)) return;
            if (seat.getAnchor().equals(helper.absolutePos(to))) return; // the seat has caught up: not the moment this is about
            clicked[0] = true;
            helper.useBlock(to, other);
        });
        helper.runAfterDelay(14, () -> {
            int seats = helper.getLevel().getEntitiesOfClass(com.ideomancer.ideomod.block.machine.MachineSeatEntity.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(to)).inflate(2.0)).size();
            if (!clicked[0]) helper.fail("never saw the Seat down with its seat still to catch up", to);
            else if (other.getVehicle() != null) helper.fail("the second player was given a seat on a Seat someone sits in", to);
            else if (seats != 1) helper.fail("expected one seat for the one Seat, found " + seats, to);
            else if (rider.getVehicle() == null) helper.fail("the rider fell out", to);
            else helper.succeed();
        });
    }

    /**
     * A rider who logs out while the Seat is being moved comes back sitting on it. The seat is saved
     * with its rider and taken out of the world; here it is saved mid-move, removed, and loaded back
     * from that save after the block has landed. It used to come back knowing only the place the
     * block had left, and put the rider off there.
     */
    @GameTest(template = EMPTY)
    public static void seatSavedMidMoveComesBackOnItsBlock(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, 2, 3), to = new BlockPos(2, 3, 3);
        placeSeat(helper, from);
        Player player = sitIn(helper, from, Direction.NORTH);
        helper.setBlock(2, 1, 3, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        helper.runAfterDelay(2, () -> helper.setBlock(2, 0, 3, Blocks.REDSTONE_BLOCK));
        net.minecraft.nbt.CompoundTag[] saved = {null};
        helper.onEachTick(() -> {
            if (saved[0] != null || !helper.getBlockState(to).is(Blocks.MOVING_PISTON)) return;
            if (!(player.getVehicle() instanceof com.ideomancer.ideomod.block.machine.MachineSeatEntity seat)) return;
            if (seat.getY() <= helper.absolutePos(from).getY() + com.ideomancer.ideomod.block.machine.MachineSeatEntity.SEAT_HEIGHT + 0.01) return; // not following the move yet
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            if (!seat.save(tag)) return;
            saved[0] = tag;
            player.stopRiding();
            seat.discard();
        });
        helper.runAfterDelay(14, () -> {
            if (saved[0] == null) { helper.fail("the seat was never saved mid-move", to); return; }
            if (!helper.getBlockState(to).is(ModBlocks.MACHINE_SEAT.get())) { helper.fail("the Seat did not land", to); return; }
            net.minecraft.world.entity.Entity back = net.minecraft.world.entity.EntityType.loadEntityRecursive(saved[0], helper.getLevel(), e -> e);
            if (back == null) { helper.fail("the saved seat did not load", to); return; }
            helper.getLevel().addFreshEntity(back);
            player.startRiding(back);
        });
        helper.runAfterDelay(18, () -> {
            if (!(player.getVehicle() instanceof com.ideomancer.ideomod.block.machine.MachineSeatEntity seat)) { helper.fail("back from the save, the rider was put off the Seat", to); return; }
            if (!seat.getAnchor().equals(helper.absolutePos(to))) helper.fail("back from the save, the seat is at " + seat.getAnchor() + ", not on its block", to);
            else if (Math.abs(seat.getY() - (helper.absolutePos(to).getY() + com.ideomancer.ideomod.block.machine.MachineSeatEntity.SEAT_HEIGHT)) > 0.01) helper.fail("the seat is not on the block: y " + seat.getY(), to);
            else helper.succeed();
        });
    }

    // ==================== Leaving a server: settings the local file leaves out (2026-11-27) ====================

    /**
     * After leaving a server, a setting this game's own config file does not mention goes back to
     * its built-in default. It used to keep the server's value until the game was restarted: the
     * file is read over the current values, and those were the server's. Here the file is swapped
     * for an empty one for a moment (and put back), a "server" sends a Seat repeat of 37 and a
     * push limit of 99, and the client leaves. Own batch: it changes global settings for a moment.
     */
    @GameTest(template = EMPTY, batch = "config")
    public static void leavingAServerRestoresDefaultsForSettingsTheFileLeavesOut(GameTestHelper helper) {
        java.nio.file.Path file = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("ideomod").resolve("ideomod.json");
        int seatBefore = IdeomodConfig.getSeatRepeatInterval();
        String sent = IdeomodConfig.toNetworkString()
                .replace("\"repeat_interval\":" + seatBefore, "\"repeat_interval\":37")
                .replace("\"base_push_limit\":" + CONFIGURED_PUSH_LIMIT, "\"base_push_limit\":99");
        byte[] original = null;
        int seatDuring, seatAfter, pushAfter;
        try {
            if (java.nio.file.Files.exists(file)) original = java.nio.file.Files.readAllBytes(file);
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.writeString(file, "{}");
            IdeomodConfig.applyServerConfig(sent);
            seatDuring = IdeomodConfig.getSeatRepeatInterval();
            IdeomodConfig.restoreLocalConfig();
            seatAfter = IdeomodConfig.getSeatRepeatInterval();
            pushAfter = IdeomodConfig.getBasePushLimit();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        } finally {
            try {
                if (original != null) java.nio.file.Files.write(file, original);
                else java.nio.file.Files.deleteIfExists(file);
            } catch (java.io.IOException e) { throw new IllegalStateException(e); }
            IdeomodConfig.reloadConfig(); // back to the run's own file
        }
        if (seatDuring != 37) helper.fail("the server's Seat repeat was not taken: " + seatDuring);
        else if (seatAfter != 10) helper.fail("after leaving, the Seat repeat is " + seatAfter + ": the built-in 10 expected (the file is empty)");
        else if (pushAfter != 12) helper.fail("after leaving, the push limit is " + pushAfter + ": the built-in 12 expected (the file is empty)");
        else if (IdeomodConfig.getBasePushLimit() != CONFIGURED_PUSH_LIMIT) helper.fail("the run's own config did not come back: push limit " + IdeomodConfig.getBasePushLimit());
        else helper.succeed();
    }

    // ==================== The same item over an occupied machine slot (2026-11-27) ====================

    /**
     * Clicking a machine's occupied slot with the same item in hand, or dragging that item across
     * it, leaves the machine as it was set. Both make the menu set the slot again to what it
     * already holds, which used to count as a change of item: the settings went back to their
     * defaults (here a Repeater's delay of 3 and its input face) while the block state kept the
     * old delay. Goes through the real menu clicks.
     */
    @GameTest(template = EMPTY)
    public static void sameItemOverAnOccupiedMachineSlotChangesNothing(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.MACHINE_BLOCK.get());
        ((MachineFrameBlockEntity) helper.getBlockEntity(pos)).setItem(0, new ItemStack(Items.REPEATER));
        if (!(helper.getBlockState(pos).getBlock() instanceof com.ideomancer.ideomod.block.machine.MachineRepeaterBlock)
                || !(helper.getBlockEntity(pos) instanceof MachineFrameBlockEntity be)) { helper.fail("a repeater did not make a Machine Repeater", pos); return; }
        be.setRepeaterDelay(3);
        be.setInputFace(Direction.WEST);
        Player player = helper.makeMockPlayer();
        net.minecraft.world.inventory.AbstractContainerMenu menu = be.createMenu(1, player.getInventory(), player);
        java.util.function.Supplier<String> wrong = () -> {
            if (!(helper.getBlockEntity(pos) instanceof MachineFrameBlockEntity now)) return "the machine is gone";
            if (now.getRepeaterDelay() != 3) return "the delay went from 3 to " + now.getRepeaterDelay();
            if (now.getInputFace() != Direction.WEST) return "the input face went from west to " + now.getInputFace();
            if (helper.getBlockState(pos).getValue(com.ideomancer.ideomod.block.machine.MachineRepeaterBlock.DELAY) != 3) return "the block state lost its delay";
            if (!now.getItem(0).is(Items.REPEATER) || now.getItem(0).getCount() != 1) return "the slot holds " + now.getItem(0);
            return null;
        };

        menu.setCarried(new ItemStack(Items.REPEATER, 2));
        menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
        String problem = wrong.get();
        if (problem != null) { helper.fail("after a click with the same item: " + problem, pos); return; }

        int free = 2; // the first slot of the player's inventory, after the machine's two
        menu.clicked(-999, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(0, 0), net.minecraft.world.inventory.ClickType.QUICK_CRAFT, player);
        menu.clicked(0, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(1, 0), net.minecraft.world.inventory.ClickType.QUICK_CRAFT, player);
        menu.clicked(free, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(1, 0), net.minecraft.world.inventory.ClickType.QUICK_CRAFT, player);
        menu.clicked(-999, net.minecraft.world.inventory.AbstractContainerMenu.getQuickcraftMask(2, 0), net.minecraft.world.inventory.ClickType.QUICK_CRAFT, player);
        problem = wrong.get();
        if (!menu.getSlot(free).getItem().is(Items.REPEATER)) helper.fail("the drag did not happen: nothing reached the inventory slot", pos);
        else if (problem != null) helper.fail("after a drag with the same item: " + problem, pos);
        else helper.succeed();
    }

    // ==================== A player's queued portal move is checked again (2026-11-27) ====================

    /** A real server player (not in the player list) whose packets go nowhere, standing at a spot in the test. */
    private static net.minecraft.server.level.ServerPlayer portalTestPlayer(GameTestHelper helper, net.minecraft.world.phys.Vec3 at) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "portal-test"));
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), player);
        net.minecraft.world.phys.Vec3 abs = helper.absoluteVec(at);
        player.setPos(abs.x, abs.y, abs.z);
        return player;
    }

    /**
     * A player's move through a portal is queued to run after their movement packet, and on a busy
     * server that can be up to three ticks later. A player who has stepped out of the portal by
     * then, or died, is not sent through (here: not scattered by an unlinked portal); one who is
     * still standing in it is. It used to check only that the player and the portal still existed.
     * (Raw copper corners, which no other test uses: the tests of a batch share one world, and a
     * ring with another test's corners links to that test's ring instead of staying unlinked.)
     */
    @GameTest(template = EMPTY, batch = "portals")
    public static void queuedPortalMoveLeavesAPlayerWhoSteppedOutOrDied(GameTestHelper helper) {
        buildPortalRing(helper, ModBlocks.COBBLED_ODDSTONE.get(), Blocks.RAW_COPPER_BLOCK);
        if (!lightPortal(helper, 2, 1, 3)) { helper.fail("the portal did not light"); return; }
        BlockPos portal = new BlockPos(3, 2, 3);
        BlockPos abs = helper.absolutePos(portal);
        net.minecraft.world.phys.Vec3 inside = new net.minecraft.world.phys.Vec3(3.5, 2.0, 3.5);
        net.minecraft.server.level.ServerPlayer stays = portalTestPlayer(helper, inside);
        net.minecraft.server.level.ServerPlayer stepsOut = portalTestPlayer(helper, inside);
        net.minecraft.server.level.ServerPlayer dies = portalTestPlayer(helper, inside);
        BlockState state = helper.getBlockState(portal);
        for (net.minecraft.server.level.ServerPlayer p : List.of(stays, stepsOut, dies)) {
            state.entityInside(helper.getLevel(), abs, p); // queues the move
        }
        net.minecraft.world.phys.Vec3 outside = helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2.0, 6.5));
        stepsOut.setPos(outside.x, outside.y, outside.z);
        dies.setHealth(0.0f);
        net.minecraft.world.phys.Vec3 diedAt = dies.position();
        helper.runAfterDelay(6, () -> {
            if (stays.position().distanceTo(helper.absoluteVec(inside)) < 50) helper.fail("a player standing in the unlinked portal was not thrown out (nothing was tested)", portal);
            else if (stepsOut.position().distanceTo(outside) > 1) helper.fail("a player who had stepped out of the portal was sent through all the same, to " + stepsOut.blockPosition(), portal);
            else if (dies.position().distanceTo(diedAt) > 1) helper.fail("a player who had died was sent through all the same, to " + dies.blockPosition(), portal);
            else helper.succeed();
        });
    }

    // ==================== A pulse in flight and a cut in progress are saved (2026-11-27) ====================

    /**
     * A pulse on its way down a line of Tracks is saved with the Track holding it. The pulse is
     * caught at the middle Track of a line; that Track's save data is then loaded into a Track at
     * the head of a second line, with the tick the game would have saved for it, as when its chunk
     * comes back from disk: the pulse goes on down the second line. Until 2026-11-27 the pulse was
     * kept in a map in memory, the save had nothing of it, and it was lost.
     */
    @GameTest(template = EMPTY, batch = "tracks")
    public static void trackPulseInFlightIsSavedWithItsTrack(GameTestHelper helper) {
        trackLine(helper, 1, 3, 1, 1);
        trackLine(helper, 3, 5, 1, 4);
        BlockPos middle = new BlockPos(2, 1, 1), copy = new BlockPos(2, 1, 4);
        helper.runAfterDelay(2, () -> helper.setBlock(0, 1, 1, Blocks.REDSTONE_BLOCK));
        boolean[] caught = {false}, reached = {false};
        helper.onEachTick(() -> {
            if (trackPower(helper, 5, 1, 4) > 0) reached[0] = true;
            if (caught[0] || !(helper.getBlockEntity(middle) instanceof MachineFrameBlockEntity be)) return;
            net.minecraft.nbt.CompoundTag tag = be.saveWithFullMetadata();
            if (!tag.contains("TrackPending")) return;
            caught[0] = true;
            helper.setBlock(copy, helper.getBlockState(middle));
            helper.getBlockEntity(copy).load(tag);
            helper.getLevel().scheduleTick(helper.absolutePos(copy), ModBlocks.MACHINE_TRACK.get(), 1);
        });
        helper.runAfterDelay(20, () -> {
            if (!caught[0]) helper.fail("the save of a Track holding a pulse had nothing of the pulse in it", middle);
            else if (!reached[0]) helper.fail("the pulse loaded back from the save did not go on down the line", new BlockPos(5, 1, 4));
            else if (trackPower(helper, 5, 1, 4) != 0 || trackPower(helper, 2, 1, 4) != 0) helper.fail("the line stayed lit after the loaded pulse", copy);
            else if (helper.getBlockEntity(copy).saveWithFullMetadata().contains("TrackPending")) helper.fail("the Track still holds the pulse it passed on", copy);
            else helper.succeed();
        });
    }

    /**
     * A Drill's cut in progress is saved with the Drill. Stone takes a wooden pickaxe 23 ticks; 12
     * ticks into the cut the Drill's block entity is saved and replaced by one loaded from that
     * save, as when its chunk comes back from disk. The stone is gone about 11 ticks later, not 23:
     * the cut went on from where it was. Until 2026-11-27 the cuts were kept in a map in memory
     * and the save had nothing of them.
     */
    @GameTest(template = EMPTY)
    public static void drillCutInProgressIsSavedWithItsDrill(GameTestHelper helper) {
        BlockPos drill = new BlockPos(2, 2, 3), stone = new BlockPos(3, 2, 3);
        helper.setBlock(stone, Blocks.STONE);
        placeDrill(helper, drill, new ItemStack(Items.WOODEN_PICKAXE));
        helper.runAfterDelay(2, () -> helper.setBlock(1, 2, 3, Blocks.REDSTONE_BLOCK));
        boolean[] saved = {false};
        helper.runAfterDelay(14, () -> {
            net.minecraft.server.level.ServerLevel level = helper.getLevel();
            BlockPos abs = helper.absolutePos(drill);
            if (!(level.getBlockEntity(abs) instanceof MachineFrameBlockEntity be)) return;
            net.minecraft.nbt.CompoundTag tag = be.saveWithFullMetadata();
            if (!tag.contains("DrillCuts")) return;
            saved[0] = true;
            level.removeBlockEntity(abs);
            level.setBlockEntity(BlockEntity.loadStatic(abs, level.getBlockState(abs), tag));
        });
        helper.runAfterDelay(20, () -> {
            if (saved[0] && !helper.getBlockState(stone).is(Blocks.STONE)) helper.fail("the stone broke too soon after the Drill was loaded back", stone);
        });
        helper.runAfterDelay(31, () -> {
            if (!saved[0]) helper.fail("the save of a Drill in the middle of a cut had nothing of the cut in it", drill);
            else if (!helper.getBlockState(stone).isAir()) helper.fail("loaded back from its save, the Drill started the cut again from nothing", stone);
            else if (helper.getBlockEntity(drill).saveWithFullMetadata().contains("DrillCuts")) helper.fail("the Drill's save still holds a cut that is done", drill);
            else helper.succeed();
        });
    }

    // ==================== Things kept too long: a pipe's input face, a resolved move, the tab's list (2026-11-27) ====================

    /**
     * The face an item is put into a Machine Pipe through belongs to that pipe and that insert. An
     * insert that is only tried (simulated) used to leave its face behind for the whole thread, and
     * the next pipe given an item, whichever it was, took it as the side its item came in by.
     */
    @GameTest(template = EMPTY)
    public static void pipeInputFaceIsNotLeftBehindOrTakenByAnotherPipe(GameTestHelper helper) {
        BlockPos a = new BlockPos(1, 1, 1), b = new BlockPos(4, 1, 4), c = new BlockPos(1, 1, 4);
        for (BlockPos pos : List.of(a, b, c)) helper.setBlock(pos, ModBlocks.MACHINE_PIPE.get());
        var pipeA = (com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(a);
        var pipeB = (com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(b);
        var pipeC = (com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity) helper.getBlockEntity(c);
        int transit = com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity.TRANSIT_SLOT;
        var westOfA = pipeA.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElse(null);
        var northOfC = pipeC.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElse(null);
        if (westOfA == null || northOfC == null) { helper.fail("no item handler on a Machine Pipe", a); return; }

        if (!westOfA.insertItem(0, new ItemStack(Items.COBBLESTONE), true).isEmpty()) { helper.fail("a tried insert into an empty pipe was refused", a); return; }
        pipeB.setItem(transit, new ItemStack(Items.COBBLESTONE));
        if (pipeB.getLastInputFace() != null) { helper.fail("a pipe took the face of an insert tried on another pipe: " + pipeB.getLastInputFace(), b); return; }

        westOfA.insertItem(0, new ItemStack(Items.COBBLESTONE), true);
        pipeA.setItem(transit, new ItemStack(Items.COBBLESTONE));
        if (pipeA.getLastInputFace() != null) { helper.fail("an insert that was only tried left its face behind: " + pipeA.getLastInputFace(), a); return; }

        if (!northOfC.insertItem(0, new ItemStack(Items.COBBLESTONE), false).isEmpty()) { helper.fail("a real insert into an empty pipe was refused", c); return; }
        if (pipeC.getLastInputFace() != Direction.NORTH) helper.fail("a real insert through the north face was noted as " + pipeC.getLastInputFace(), c);
        else helper.succeed();
    }

    /**
     * A move made by the mod's own mover (Tracks, Repulsers, Machine Pistons) leaves no resolved
     * move recorded on the thread. The record is for vanilla's piston code, which takes it at once;
     * the mover read its own result and never took it, so it stayed, holding its world.
     */
    @GameTest(template = EMPTY)
    public static void ownMoverLeavesNoResolvedMoveBehind(GameTestHelper helper) {
        BlockPos pusher = new BlockPos(1, 1, 2), moved = new BlockPos(2, 1, 2);
        helper.setBlock(pusher, Blocks.IRON_BLOCK);
        helper.setBlock(moved, Blocks.STONE);
        com.ideomancer.ideomod.block.movement.ResolvedMoves.take(); // whatever an earlier test's piston left
        BlockPos step = helper.absolutePos(moved).subtract(helper.absolutePos(pusher));
        Direction toward = Direction.getNearest(step.getX(), step.getY(), step.getZ());
        boolean went = com.ideomancer.ideomod.block.movement.BlockMoveHelper.moveBlockAt(
                helper.getLevel(), helper.absolutePos(pusher), helper.absolutePos(moved), toward);
        if (!went) helper.fail("the block was not moved (nothing was tested)", moved);
        else if (com.ideomancer.ideomod.block.movement.ResolvedMoves.take() != null) helper.fail("the mover left its resolved move, and its world, recorded on the thread", moved);
        else helper.succeed();
    }

    /**
     * The Framed Blocks tab's list of frameable blocks is made again after tags are loaded or
     * received. Nothing used to empty it: the tab kept the first world's list for the session.
     * (Server side this can only show that the list is let go of; the tab itself is the client's.)
     */
    @GameTest(template = EMPTY)
    public static void frameableListIsLetGoWhenTagsAreUpdated(GameTestHelper helper) {
        try {
            java.lang.reflect.Field cache = com.ideomancer.ideomod.registry.ModCreativeTabs.class.getDeclaredField("cachedFrameableBlocks");
            cache.setAccessible(true);
            cache.set(null, new ArrayList<Block>()); // a list from "the world before"
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.TagsUpdatedEvent(helper.getLevel().registryAccess(), false, false));
            Object after = cache.get(null);
            cache.set(null, null);
            if (after != null) helper.fail("the tab's list of frameable blocks was kept through a tag update");
            else helper.succeed();
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    // ==================== The stickiness system (1.21.1 line 2026-11-24, this line 2026-11-27) ====================

    /**
     * Stickiness has one authority (block.movement.Stickiness). The loader's two hooks, which the
     * game's piston code and other mods call, must say exactly what the system says: checked for
     * the states of every block of ours against a spread of neighbours. A block that answers the
     * hooks itself instead of implementing StickyBlock fails here. Also holds a few of the
     * system's whole answers, so the one-call questions stay true to the rules.
     */
    @GameTest(template = EMPTY)
    public static void stickinessSystemAndLoaderHooksAgree(GameTestHelper helper) {
        java.util.List<Block> ours = new java.util.ArrayList<>();
        for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Ideomod.MOD_ID)) ours.add(block);
        }
        java.util.function.BiFunction<Block, Integer, java.util.List<BlockState>> sample = (block, cap) -> {
            java.util.List<BlockState> all = block.getStateDefinition().getPossibleStates();
            if (all.size() <= cap) return all;
            java.util.List<BlockState> some = new java.util.ArrayList<>();
            int step = all.size() / cap + 1;
            if (step % 2 == 0) step++;            // an odd step walks through every property's values
            for (int i = 0; i < all.size(); i += step) some.add(all.get(i));
            return some;
        };
        java.util.List<BlockState> neighbours = new java.util.ArrayList<>(java.util.List.of(
                Blocks.SLIME_BLOCK.defaultBlockState(), Blocks.HONEY_BLOCK.defaultBlockState(),
                Blocks.STONE.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState(), Blocks.AIR.defaultBlockState()));
        for (Block block : ours) neighbours.addAll(sample.apply(block, 24));

        java.util.List<String> problems = new java.util.ArrayList<>();
        int stickyBlocks = 0;
        long pairs = 0;
        for (Block block : ours) {
            boolean ourInterface = block instanceof com.ideomancer.ideomod.block.movement.StickyBlock;
            if (ourInterface) stickyBlocks++;
            String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
            for (BlockState state : sample.apply(block, 512)) {
                if (state.isStickyBlock() != com.ideomancer.ideomod.block.movement.Stickiness.isSticky(state)) {
                    problems.add(name + ": the loader's hook and the system disagree on whether it is sticky");
                    break;
                }
                if (!ourInterface && state.isStickyBlock()) {
                    problems.add(name + " is sticky but is not a StickyBlock");
                    break;
                }
                boolean bad = false;
                for (BlockState other : neighbours) {
                    pairs++;
                    if (state.canStickTo(other) != com.ideomancer.ideomod.block.movement.Stickiness.sticksTo(state, other)) {
                        problems.add(name + ": the loader's hook and the system disagree on sticking to " + other.getBlock());
                        bad = true;
                        break;
                    }
                }
                if (bad) break;
            }
        }
        if (stickyBlocks < 10) problems.add("only " + stickyBlocks + " blocks of ours are StickyBlocks");

        // vanilla blocks go through the loader, and keep vanilla's rule
        BlockState slime = Blocks.SLIME_BLOCK.defaultBlockState(), honey = Blocks.HONEY_BLOCK.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState oddstone = ModBlocks.ODDSTONE.get().defaultBlockState();
        BlockState oddSlimeNorth = ModBlocks.ODD_SLIME.get().defaultBlockState()
                .setValue(com.ideomancer.ideomod.block.OddSlimeBlock.FACING, Direction.NORTH);
        record Case(String what, boolean expected, boolean actual) {}
        java.util.List<Case> cases = java.util.List.of(
                new Case("slime is sticky", true, com.ideomancer.ideomod.block.movement.Stickiness.isSticky(slime)),
                new Case("stone is sticky", false, com.ideomancer.ideomod.block.movement.Stickiness.isSticky(stone)),
                new Case("slime and honey stick together", false, com.ideomancer.ideomod.block.movement.Stickiness.stickTogether(slime, honey)),
                new Case("slime grabs stone", true, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(slime, stone, Direction.NORTH)),
                new Case("stone grabs slime", false, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(stone, slime, Direction.NORTH)),
                new Case("Oddstone grabs slime", true, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(oddstone, slime, Direction.NORTH)),
                new Case("slime grabs Oddstone", false, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(slime, oddstone, Direction.NORTH)),
                new Case("slime pulls Oddstone along behind it", false, com.ideomancer.ideomod.block.movement.Stickiness.pullsAlong(slime, oddstone, Direction.NORTH)),
                new Case("Oddstone pulls slime along behind it", true, com.ideomancer.ideomod.block.movement.Stickiness.pullsAlong(oddstone, slime, Direction.NORTH)),
                new Case("Oddstone grabs Oddstone by touch", false, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(oddstone, oddstone, Direction.NORTH)),
                new Case("Odd Slime pushed the way it faces grabs stone", true, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(oddSlimeNorth, stone, Direction.NORTH)),
                new Case("Odd Slime pushed another way grabs stone", false, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(oddSlimeNorth, stone, Direction.EAST)),
                new Case("Odd Slime pushed another way pulls stone along", false, com.ideomancer.ideomod.block.movement.Stickiness.pullsAlong(oddSlimeNorth, stone, Direction.EAST)),
                new Case("Odd Slime grabs slime", false, com.ideomancer.ideomod.block.movement.Stickiness.grabsSideways(oddSlimeNorth, slime, Direction.NORTH)));
        for (Case c : cases) {
            if (c.expected() != c.actual()) problems.add("\"" + c.what() + "\" should be " + c.expected());
        }

        if (problems.isEmpty()) helper.succeed();
        else helper.fail(problems.size() + " stickiness problem(s) over " + pairs + " pairs: "
                + String.join("; ", problems.subList(0, Math.min(10, problems.size()))));
    }

    /**
     * The pair rules for the block BEHIND a moving block, through a real piston: three sticky
     * pistons each pull a block back with another block behind it.
     *   slime with Oddstone behind it: the Oddstone stays (slime may not drag Oddstone);
     *   Odd Slime facing the way it is pulled, stone behind it: the stone comes along;
     *   Odd Slime facing another way, stone behind it: the stone stays (not sticky for this pull).
     * This is the one place where the piston mixin adds to an answer the game has already got
     * from the two blocks.
     */
    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void blockBehindAPulledBlockFollowsThePairRules(GameTestHelper helper) {
        BlockState oddSlimeFacingPull = ModBlocks.ODD_SLIME.get().defaultBlockState()
                .setValue(com.ideomancer.ideomod.block.OddSlimeBlock.FACING, Direction.WEST);
        BlockState oddSlimeFacingUp = ModBlocks.ODD_SLIME.get().defaultBlockState()
                .setValue(com.ideomancer.ideomod.block.OddSlimeBlock.FACING, Direction.UP);
        BlockState[] pulled = {Blocks.SLIME_BLOCK.defaultBlockState(), oddSlimeFacingPull, oddSlimeFacingUp};
        BlockState[] behind = {ModBlocks.ODDSTONE.get().defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState()};
        boolean[] comesAlong = {false, true, false};
        String[] what = {"slime with Oddstone behind", "Odd Slime facing the pull with stone behind", "Odd Slime facing up with stone behind"};

        for (int row = 0; row < 3; row++) {
            int z = 1 + row * 2;
            helper.setBlock(new BlockPos(1, 2, z), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
            helper.setBlock(new BlockPos(0, 2, z), Blocks.REDSTONE_BLOCK);       // out: head at x=2
        }
        helper.runAfterDelay(6, () -> {
            for (int row = 0; row < 3; row++) {
                helper.setBlock(new BlockPos(3, 2, 1 + row * 2), pulled[row]);
                helper.setBlock(new BlockPos(4, 2, 1 + row * 2), behind[row]);
            }
        });
        helper.runAfterDelay(8, () -> {
            for (int row = 0; row < 3; row++) helper.setBlock(new BlockPos(0, 2, 1 + row * 2), Blocks.AIR);   // back in
        });
        helper.runAfterDelay(20, () -> {
            for (int row = 0; row < 3; row++) {
                int z = 1 + row * 2;
                if (!helper.getBlockState(new BlockPos(2, 2, z)).is(pulled[row].getBlock())) {
                    helper.fail(what[row] + ": the piston did not pull its block back (x=2 holds "
                            + helper.getBlockState(new BlockPos(2, 2, z)).getBlock() + ")", new BlockPos(2, 2, z));
                    return;
                }
                BlockPos expected = new BlockPos(comesAlong[row] ? 3 : 4, 2, z);
                if (!helper.getBlockState(expected).is(behind[row].getBlock())) {
                    helper.fail(what[row] + ": the block behind should have " + (comesAlong[row] ? "come along" : "stayed")
                            + " (x=3 holds " + helper.getBlockState(new BlockPos(3, 2, z)).getBlock()
                            + ", x=4 holds " + helper.getBlockState(new BlockPos(4, 2, z)).getBlock() + ")", expected);
                    return;
                }
            }
            helper.succeed();
        });
    }
}
