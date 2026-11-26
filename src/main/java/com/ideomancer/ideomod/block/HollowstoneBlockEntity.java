package com.ideomancer.ideomod.block;

import com.ideomancer.ideomod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Block entity for Hollowstone. Stores the inner decorative block: which block, and the state it
 * was put in with (a furnace's facing, a log's axis).
 *
 * Unlike FramedBlockEntity, this is purely cosmetic — no behavior delegation,
 * no sticky type, no light level sync. Just stores which block state to render inside. The inner
 * block is never a block in the world while it is in here: a furnace inside has no block entity
 * of its own and does nothing.
 *
 * SAVED AS (the same tags in the chunk, in the client update, and on a Hollowstone item):
 *   InnerBlock: "minecraft:furnace"                      the block's id, always
 *   InnerState: {Name: "minecraft:furnace", Properties: {facing: "east", lit: "false"}}
 *                                                        only when the state is not the block's
 *                                                        default one
 * Saves from before 2026-11-26 have InnerBlock alone; they load as the default state. InnerState
 * counts only when it names the same block as InnerBlock, so a tag whose InnerBlock was changed
 * on its own (a command, older code) is read as that block's default state.
 *
 * Client sync via getUpdateTag/getUpdatePacket so the renderer knows what to draw.
 *
 * MOVED BY PISTONS (2026-11-26, the Ideomancer): the inner block and its state travel with the
 * block (IPistonMovable, the same tags as above). Until then a Hollowstone could not be moved.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class HollowstoneBlockEntity extends BlockEntity
        implements com.ideomancer.ideomod.block.movement.IPistonMovable {

    public static final String TAG_INNER_BLOCK = "InnerBlock";
    public static final String TAG_INNER_STATE = "InnerState";

    /** The inner block's registry name (e.g. "minecraft:stone") */
    private ResourceLocation innerBlockId = null;

    /** The inner block's state, or null when there is none or its block is unknown (its mod is gone). */
    private BlockState innerState = null;

    /** InnerState as it was loaded, kept only while its block is unknown, so that saving does not drop it. */
    private CompoundTag unknownStateTag = null;

    /** Flag for inner block placement on break (set by playerWillDestroy) */
    private boolean placeInnerOnRemove = false;

    public HollowstoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HOLLOW_STONE.get(), pos, state);
    }

    // ========================================================================
    // INNER BLOCK ACCESS
    // ========================================================================

    /** Puts a block inside in its default state. */
    public void setInnerBlock(ResourceLocation blockId) {
        this.innerBlockId = blockId;
        this.innerState = resolve(blockId, null);
        this.unknownStateTag = null;
        changed();
    }

    /** Puts a block inside in the given state. */
    public void setInnerState(BlockState state) {
        this.innerBlockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        this.innerState = state;
        this.unknownStateTag = null;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(),
                    Block.UPDATE_ALL);
        }
    }

    @Nullable
    public ResourceLocation getInnerBlockId() {
        return innerBlockId;
    }

    public boolean hasInnerBlock() {
        return innerBlockId != null;
    }

    /** The inner block, or null when there is none or its id names no block. */
    @Nullable
    public Block getInnerBlock() {
        return innerState == null ? null : innerState.getBlock();
    }

    /** The inner block's state as it was put in, or null when there is none or its id names no block. */
    @Nullable
    public BlockState getInnerState() {
        return innerState;
    }

    // ========================================================================
    // THE INNER BLOCK ON A HOLLOWSTONE ITEM
    // ========================================================================

    /** The block entity data a Hollowstone item carries (its BlockEntityTag), or null. */
    @Nullable
    private static CompoundTag itemData(net.minecraft.world.item.ItemStack stack) {
        return stack.getTagElement("BlockEntityTag");
    }

    /**
     * The inner block carried by a Hollowstone item (BlockEntityTag.InnerBlock), as framed block
     * items carry theirs. Silk Touch drops a filled Hollowstone this way; placing it restores the fill.
     */
    @Nullable
    public static ResourceLocation getInnerBlockIdFromStack(net.minecraft.world.item.ItemStack stack) {
        CompoundTag beTag = itemData(stack);
        return beTag == null ? null : readId(beTag);
    }

    /** The inner block's state carried by a Hollowstone item, or null if it carries none (or an unknown block). */
    @Nullable
    public static BlockState getInnerStateFromStack(net.minecraft.world.item.ItemStack stack) {
        CompoundTag beTag = itemData(stack);
        return beTag == null ? null : resolve(readId(beTag), stateTag(beTag));
    }

    /** Makes a Hollowstone item carry this inner block state; placing it gives the filled block back. */
    public static void setInnerStateOnStack(net.minecraft.world.item.ItemStack stack, BlockState innerState) {
        CompoundTag beTag = new CompoundTag();
        writeInner(beTag, BuiltInRegistries.BLOCK.getKey(innerState.getBlock()), innerState, null);
        stack.getOrCreateTag().put("BlockEntityTag", beTag);
    }

    // ========================================================================
    // INNER BLOCK PLACEMENT ON BREAK
    // ========================================================================

    public void markForInnerBlockPlacement() {
        this.placeInnerOnRemove = true;
    }

    public boolean shouldPlaceInnerBlock() {
        return placeInnerOnRemove && hasInnerBlock();
    }

    // ========================================================================
    // NBT SAVE / LOAD
    // ========================================================================

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (innerBlockId != null) {
            writeInner(tag, innerBlockId, innerState, unknownStateTag);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        readInner(tag);
    }

    // ========================================================================
    // PISTON MOVES (the same tags as the save)
    // ========================================================================

    @Override
    public CompoundTag saveMovementData() {
        CompoundTag tag = new CompoundTag();
        if (innerBlockId != null) {
            writeInner(tag, innerBlockId, innerState, unknownStateTag);
        }
        return tag;
    }

    @Override
    public void loadMovementData(CompoundTag tag) {
        readInner(tag);
        changed();   // the client's new block entity here is empty until it is told
    }

    private void readInner(CompoundTag tag) {
        CompoundTag stateTag = stateTag(tag);
        innerBlockId = readId(tag); // null (empty) if malformed
        innerState = resolve(innerBlockId, stateTag);
        unknownStateTag = innerBlockId != null && innerState == null && stateTag != null ? stateTag.copy() : null;
    }

    /** InnerBlock, and InnerState unless the state is the block's default one (see the class comment). */
    private static void writeInner(CompoundTag tag, ResourceLocation id, @Nullable BlockState state,
                                   @Nullable CompoundTag unknownStateTag) {
        tag.putString(TAG_INNER_BLOCK, id.toString());
        if (state != null) {
            if (state != state.getBlock().defaultBlockState()) {
                tag.put(TAG_INNER_STATE, NbtUtils.writeBlockState(state));
            }
        } else if (unknownStateTag != null) {
            tag.put(TAG_INNER_STATE, unknownStateTag.copy());
        }
    }

    @Nullable
    private static CompoundTag stateTag(CompoundTag tag) {
        return tag.contains(TAG_INNER_STATE, Tag.TAG_COMPOUND) ? tag.getCompound(TAG_INNER_STATE) : null;
    }

    /** The inner block's id: InnerBlock, or the name in InnerState if InnerBlock is missing. Null if neither parses. */
    @Nullable
    private static ResourceLocation readId(CompoundTag tag) {
        if (tag.contains(TAG_INNER_BLOCK)) {
            return ResourceLocation.tryParse(tag.getString(TAG_INNER_BLOCK));
        }
        CompoundTag stateTag = stateTag(tag);
        return stateTag == null ? null : ResourceLocation.tryParse(stateTag.getString("Name"));
    }

    /**
     * The state for an inner block id and its saved state tag (which may be missing: the default
     * state). Null if the id is null or names no block.
     */
    @Nullable
    private static BlockState resolve(@Nullable ResourceLocation id, @Nullable CompoundTag stateTag) {
        if (id == null) return null;
        Block block = BuiltInRegistries.BLOCK.get(id);
        // If the block ID is invalid, BuiltInRegistries returns air
        if (block == Blocks.AIR && !id.equals(BuiltInRegistries.BLOCK.getDefaultKey())) return null;
        if (stateTag != null && id.equals(ResourceLocation.tryParse(stateTag.getString("Name")))) {
            return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), stateTag);
        }
        return block.defaultBlockState();
    }

    // ========================================================================
    // CLIENT SYNC (same pattern as FramedBlockEntity)
    // ========================================================================

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
