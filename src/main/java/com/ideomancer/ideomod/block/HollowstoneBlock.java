package com.ideomancer.ideomod.block;

import com.ideomancer.ideomod.registry.ModBlocks;
import com.ideomancer.ideomod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Hollowstone — a decorative block created when lava meets Oddstone.
 *
 * Features:
 * - FILLED property: when false, displays dark opaque centers; when true,
 *   transparent centers reveal an inner decorative block rendered by BESR.
 * - Right-click with a block item to fill (cosmetic only, no behavior delegation). Any full
 *   block goes in, in the state it would have if placed there (see innerStateFor).
 * - Mining drops 5-7 Hollowstone Shards (Fortune compatible, Silk Touch drops block).
 * - Breaking a filled Hollowstone leaves the inner block in-world.
 * - Pistons move it, with the block inside as it is (HollowstoneBlockEntity is IPistonMovable),
 *   unless the block inside is one a frame cannot move either: see hasImmovableInner.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class HollowstoneBlock extends Block implements EntityBlock {

    public static final BooleanProperty FILLED = com.ideomancer.ideomod.block.ModBlockStateProperties.FILLED;

    public HollowstoneBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FILLED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FILLED);
    }

    // ========================================================================
    // BLOCK ENTITY
    // ========================================================================

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HollowstoneBlockEntity(pos, state);
    }

    // ========================================================================
    // PLACING A FILLED HOLLOWSTONE ITEM, AND MIDDLE-CLICK
    // ========================================================================

    /**
     * A Hollowstone item can carry an inner block (Silk Touch keeps it, as framed blocks do). The
     * block entity doesn't exist yet here, so FILLED is read from the item; vanilla then loads the
     * item's BlockEntityTag into the new block entity. Placed by a player, the inner block is then
     * turned by its own placement rules: see HollowstoneBlockItem.place.
     */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FILLED, innerFromStack(context.getItemInHand()) != null);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        ItemStack stack = super.getCloneItemStack(level, pos, state);
        // The item carries which block is inside, not how it is turned: placing decides that
        // (HollowstoneBlockItem.place), and items holding the same block stack whatever way the
        // block was facing. The Silk Touch drop does the same (the block's loot table).
        if (level.getBlockEntity(pos) instanceof HollowstoneBlockEntity hollowBE && hollowBE.getInnerState() != null) {
            HollowstoneBlockEntity.setInnerStateOnStack(stack, hollowBE.getInnerState().getBlock().defaultBlockState());
        }
        return stack;
    }

    /** The item's inner block, or null if it has none (or names a block that doesn't exist). */
    @Nullable
    static Block innerFromStack(ItemStack stack) {
        ResourceLocation id = HollowstoneBlockEntity.getInnerBlockIdFromStack(stack);
        if (id == null) return null;
        Block inner = BuiltInRegistries.BLOCK.get(id);
        return inner == Blocks.AIR ? null : inner;
    }

    // ========================================================================
    // RIGHT-CLICK TO FILL
    // ========================================================================

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                  Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(FILLED)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        BlockState inner = innerStateFor(held, level, pos, player, hand, hit);
        if (inner == null) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            // Store inner block in block entity
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof HollowstoneBlockEntity hollowBE) {
                hollowBE.setInnerState(inner);
            }

            // Set blockstate to FILLED=true
            level.setBlock(pos, state.setValue(FILLED, true), Block.UPDATE_ALL);

            // Consume item (not in creative)
            if (!player.isCreative()) {
                held.shrink(1);
            }

            // Play placement sound
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS,
                    1.0f, 1.0f);
        }

        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    // ========================================================================
    // WHAT MAY GO INSIDE, AND WHICH WAY ROUND
    // ========================================================================

    /**
     * The block state the held item would put inside the Hollowstone at {@code pos}, or null if
     * it may not go in.
     *
     * ANY FULL BLOCK GOES IN (the Ideomancer), including blocks that have a block entity in the
     * world (furnace, barrel, dispenser). Until 2026-11-26 those were refused here. Inside, the
     * block is only held and shown: it gets no block entity and does nothing.
     *
     * THE STATE is the one the block's own placement logic gives for this player, hand and
     * clicked face, as if the block were being placed where the Hollowstone is: a furnace faces
     * the player, a log lies along the clicked face's axis. If that logic gives nothing, another
     * block, or a state that is not full, the block's default state is used.
     *
     * REFUSED, so that nothing is lost and nothing odd gets in:
     *  - an item that is not a block's item;
     *  - an item with any data of its own (a name, contents, any item NBT at all). The bare
     *    block could not keep it, so a filled shulker box or a named furnace stays in the hand;
     *  - Hollowstone and framed blocks (blocks of this mod that hold a block themselves);
     *  - anything that is not a full cube: see isFullBlock.
     */
    @Nullable
    public static BlockState innerStateFor(ItemStack held, Level level, BlockPos pos, Player player,
                                           InteractionHand hand, BlockHitResult hit) {
        if (held.isEmpty() || !(held.getItem() instanceof BlockItem blockItem)) return null;
        if (held.hasTag()) return null;

        Block block = blockItem.getBlock();
        if (block instanceof HollowstoneBlock || block instanceof com.ideomancer.ideomod.block.frame.FramedBlock) return null;

        return innerStateFor(block, null, held, level, pos, player, hand, hit);
    }

    /**
     * The state {@code block} takes inside the Hollowstone at {@code pos}: the one its own
     * placement logic gives for this player, hand and click ({@code hit} names the Hollowstone's
     * position and the clicked face). If that logic gives nothing, another block, or a state
     * that is not full: {@code stored} (the state it had before, may be null) if that is a full
     * state of the block, else the block's default state, else null.
     *
     * Used when a block is put into a Hollowstone in the world, and when a filled Hollowstone
     * item is placed by a player (HollowstoneBlockItem.place).
     */
    @Nullable
    static BlockState innerStateFor(Block block, @Nullable BlockState stored, ItemStack stack, Level level,
                                    BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockState placed = block.getStateForPlacement(new InsidePlaceContext(player, hand, stack, hit));
        if (placed != null && placed.is(block) && isFullBlock(placed, level, pos)) return placed;
        if (stored != null && stored.is(block) && isFullBlock(stored, level, pos)) return stored;
        BlockState fallback = block.defaultBlockState();
        return isFullBlock(fallback, level, pos) ? fallback : null;
    }

    /**
     * Full cube blocks only. Buttons, levers, torches, slabs
     * and the like could be put inside, where they float in the middle.
     *
     * A full cube is a block whose collision box is the whole cube, or whose outline
     * is the whole cube and which is not walked through: soul sand, mud and honey stand a little
     * short of a full collision box but are full blocks to look at. Cobweb and powder snow have a
     * full outline and no collision, and stay out.
     */
    private static boolean isFullBlock(BlockState state, Level level, BlockPos pos) {
        if (state.isAir()) return false;
        if (state.isCollisionShapeFullBlock(level, pos)) return true;
        return Block.isShapeFullBlock(state.getShape(level, pos)) && !state.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * A placement at the Hollowstone's own position. A plain BlockPlaceContext would mean the
     * position beside the clicked face, since Hollowstone is not replaceable.
     */
    private static final class InsidePlaceContext extends BlockPlaceContext {
        InsidePlaceContext(Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
            super(player, hand, stack, hit);
            this.replaceClicked = true;
        }
    }

    // ========================================================================
    // MINING BEHAVIOR — FILLED BLOCK LEAVES INNER BLOCK IN-WORLD
    // ========================================================================
    //
    // Mined by a player, a filled Hollowstone leaves its inner block standing, except when it
    // drops itself (Silk Touch with a tool that harvests it), which keeps the inner block in
    // the item. The inner block goes back only after the drops: vanilla gives drops only if
    // the position is clear after the break, so placing it during the removal (as before
    // 2026-11-15) cost the player the shards. A break that drops nothing (wrong tool, creative)
    // puts the inner block back at once.
    //
    // Other removals (explosions, commands) still take the inner block with them (README:
    // Known rough edges).

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, net.minecraft.world.level.material.FluidState fluid) {
        BlockState inner = willHarvest || level.isClientSide() ? null : innerState(level.getBlockEntity(pos), state);
        boolean removed = super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        if (removed && inner != null) {
            level.setBlock(pos, inner, Block.UPDATE_ALL);
        }
        return removed;
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);   // the drops
        boolean silkTouch = tool.getEnchantmentLevel(
                net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH) > 0;
        if (!level.isClientSide() && !silkTouch && level.getBlockState(pos).isAir()) {
            BlockState inner = innerState(blockEntity, state);
            if (inner != null) level.setBlock(pos, inner, Block.UPDATE_ALL);
        }
    }

    // ========================================================================
    // PISTONS
    // ========================================================================

    /**
     * True for a Hollowstone holding a block that pistons cannot move. The same rule as for framed
     * blocks (PistonBaseBlockMixin, Feature 4): the inner block is in the
     * ideomod:immovable_when_framed tag (obsidian, crying obsidian, reinforced deepslate) or cannot
     * be broken (bedrock). Any other inner block moves, also one that would not move standing in
     * the world because it has a block entity there (a furnace): inside, it is only held and shown.
     */
    public static boolean hasImmovableInner(BlockState state, BlockGetter level, BlockPos pos) {
        if (!(state.getBlock() instanceof HollowstoneBlock)) return false;
        if (!(level.getBlockEntity(pos) instanceof HollowstoneBlockEntity hollowBE)) return false;
        BlockState inner = hollowBE.getInnerState();
        if (inner == null) return false;
        return inner.is(com.ideomancer.ideomod.registry.ModTags.IMMOVABLE_WHEN_FRAMED)
                || inner.getDestroySpeed(level, pos) == -1.0f;
    }

    /**
     * Destroyed while a piston was moving it (an explosion, "/setblock ... destroy"), a filled
     * Hollowstone has no block of its own in the world to leave its inner block standing, and the
     * loot table finds no block entity of ours: the inner block is in the move's data (see
     * MovingBlockEntityData.takeCarriedForDrops). It is dropped here as its item, beside whatever
     * the Hollowstone itself drops; if the Hollowstone drops as itself, that item keeps it inside
     * instead. Standing still this adds nothing.
     */
    @Override
    @SuppressWarnings("deprecation")
    public java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        java.util.List<ItemStack> drops = super.getDrops(state, builder);
        if (com.ideomancer.ideomod.block.movement.MovingBlockEntityData.takeCarriedForDrops(state, builder)
                instanceof HollowstoneBlockEntity carried && carried.getInnerState() != null) {
            Block inner = carried.getInnerState().getBlock();
            drops = new java.util.ArrayList<>(drops);
            boolean kept = false;
            for (ItemStack drop : drops) {
                if (drop.is(this.asItem())) {
                    HollowstoneBlockEntity.setInnerStateOnStack(drop, inner.defaultBlockState());
                    kept = true;
                }
            }
            if (!kept && inner.asItem() != net.minecraft.world.item.Items.AIR) {
                drops.add(new ItemStack(inner));
            }
        }
        return drops;
    }

    /** The inner block a filled Hollowstone would leave standing, or null. */
    @Nullable
    private static BlockState innerState(@Nullable BlockEntity be, BlockState state) {
        if (!state.getValue(FILLED) || !(be instanceof HollowstoneBlockEntity hollowBE) || !hollowBE.hasInnerBlock()) {
            return null;
        }
        return hollowBE.getInnerState();
    }
}
