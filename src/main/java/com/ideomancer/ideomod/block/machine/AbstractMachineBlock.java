package com.ideomancer.ideomod.block.machine;

import com.ideomancer.ideomod.block.movement.StickyBlock;
import com.ideomancer.ideomod.block.frame.FrameActivation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Abstract base class for all Machine Family blocks.
 *
 * Consolidates shared logic across machine specialization blocks:
 * - Block entity management (shared MachineFrameBlockEntity)
 * - GUI interaction (right-click to open screen)
 * - Drop handling (specialization-aware NBT drops)
 * - Creative middle-click (registry-based clone)
 * - Lifecycle hooks (FrameActivation recalculation)
 * - Stickiness (type-aware via IMachineFamily)
 * - Specialization swap on placement
 * - Redstone output query (getRedstoneOutput for MachineRedstoneHelper)
 * - GUI content height declaration (getGuiContentHeight for dynamic GUI sizing)
 *
 * Specializations override getMachineType() and add their unique behavior.
 * Redstone specializations override getRedstoneOutput() to report their
 * signal strength when powered.
 * Specializations with custom GUI layouts override getGuiContentHeight()
 * to declare how much vertical space their content area needs.
 *
 * Lifecycle hooks (onPlace/onRemove/neighborChanged) can be overridden by
 * calling super to preserve FrameActivation recalculation, or handled
 * entirely by the subclass if custom lifecycle logic is needed.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public abstract class AbstractMachineBlock extends Block implements EntityBlock, IMachineFamily, StickyBlock {

    /** Default GUI content height for specializations with no custom controls. */
    public static final int DEFAULT_GUI_CONTENT_HEIGHT = 53;

    public AbstractMachineBlock(Properties properties) {
        super(properties);
    }

    // ========================================================================
    // BLOCK ENTITY
    // ========================================================================

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineFrameBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    // ========================================================================
    // REDSTONE OUTPUT QUERY
    // ========================================================================

    /**
     * Returns the signal strength this block outputs when powered, for use
     * by MachineRedstoneHelper's shared signal detection.
     *
     * Base implementation returns 0 (non-redstone specializations like Track,
     * Trolley, Brace don't output redstone). Redstone specializations override:
     *   - Repeater: 15 when POWERED
     *   - Toggle: 15 when POWERED
     *   - Timer: 15 when POWERED
     *   - Transformer: OUTPUT_LEVEL when POWERED
     *   - Conductor: 0 (Conductor uses its own signal detection path because
     *     it's a wire, not a device — see MachineRedstoneHelper javadoc)
     *
     * @param state The current blockstate
     * @return Signal strength (0-15), or 0 if not powered / not a redstone device
     */
    public int getRedstoneOutput(BlockState state) {
        return 0;
    }

    // ========================================================================
    // SPEC ITEM CHANGE CALLBACK
    // ========================================================================

    /**
     * Called BEFORE triggerSwapCheck when the specialization item is about
     * to change. The new item is already in the slot but the block hasn't
     * been swapped yet. Use this to clean up state associated with the old
     * item (e.g., turn off wireless receivers on the old channel).
     *
     * This fires for ALL item changes — both same-block-type (oddstone
     * variants) and cross-block-type (oddstone → redstone). The block may
     * be replaced by checkAndSwap immediately after this returns, so this
     * is the LAST chance to clean up using the old item's context.
     *
     * Default: no-op.
     *
     * @param level   The world
     * @param pos     Block position
     * @param oldItem The previous specialization item
     */
    public void onSpecItemChanging(Level level, BlockPos pos, ItemStack oldItem) {
        // No-op — most specializations don't need pre-swap cleanup.
    }

    /**
     * Called AFTER triggerSwapCheck when the specialization item changed
     * but the block type stayed the same (e.g., swapping oddstone variants).
     *
     * This is NOT called when the block type changes (the old BE is dead
     * by then). Use this to re-evaluate state for the new item (e.g.,
     * check wireless signal on the new channel).
     *
     * Default: no-op.
     *
     * @param level   The world
     * @param pos     Block position
     * @param newItem The new specialization item
     */
    public void onSpecItemChanged(Level level, BlockPos pos, ItemStack newItem) {
        // No-op — most specializations don't care about same-type item changes.
    }

    // ========================================================================
    // GUI CONTENT HEIGHT
    // ========================================================================

    /**
     * Returns the content area height (in pixels) this specialization needs
     * in the Machine Family GUI.
     *
     * The GUI is assembled dynamically: top border (4px) + content area +
     * player inventory (90px) + bottom border (4px). The content area holds
     * the specialization slot, any additional slots, and specialization-
     * specific controls (buttons, labels, etc.).
     *
     * Base implementation returns DEFAULT_GUI_CONTENT_HEIGHT (53px), which
     * fits the specialization slot and one additional slot row (transit/buttons).
     *
     * Specializations with larger GUI layouts override this:
     *   - Transformer: 71px (2 rows of level buttons)
     *   - Timer: 89px (label + 2 rows of duration buttons)
     *   - Future specializations: override as needed
     *
     * This value is read live by MachineFrameMenu/Screen via
     * PositionBoundContainer, so the GUI resizes dynamically when the
     * specialization item changes while the GUI is open.
     *
     * @return Content area height in pixels
     */
    public int getGuiContentHeight() {
        return DEFAULT_GUI_CONTENT_HEIGHT;
    }

    // ========================================================================
    // GUI INTERACTION
    // ========================================================================

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                  Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof MachineFrameBlockEntity machineFrame) {
            if (player instanceof ServerPlayer serverPlayer) {
                NetworkHooks.openScreen(serverPlayer, machineFrame, pos);
            }
        }
        return InteractionResult.CONSUME;
    }

    // ========================================================================
    // STICKINESS
    // ========================================================================

    @Override
    public boolean isSticky(BlockState state) {
        return true;
    }

    @Override
    public boolean sticksTo(BlockState state, BlockState other) {
        return IMachineFamily.canMachineFamilyStickTo(getMachineType(), other);
    }

    /**
     * Whether a piston is setting this block down. Vanilla says so (movedByPiston) when a move runs its
     * course, but a move cut short (finalTick: one piston's move interrupted by another, as in fast
     * flying-machine engines) places the block as a plain placement. The mod marks that landing itself
     * (MovingBlockEntityData), so both count as a piston landing.
     */
    public static boolean placedByPiston(Level level, BlockPos pos, boolean movedByPiston) {
        return movedByPiston || (!level.isClientSide()
                && com.ideomancer.ideomod.block.movement.MovingBlockEntityData.isLanding(
                        level.dimension().location().toString(), pos));
    }

    // ========================================================================
    // LIFECYCLE -- FrameActivation recalculation
    // ========================================================================

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos,
                         BlockState oldState, boolean movedByPiston) {
        movedByPiston = placedByPiston(level, pos, movedByPiston);  // a snapped (0-tick) move too
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !state.is(oldState.getBlock())) {
            FrameActivation.markDirty(level, pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos,
                          BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            // Added !movedByPiston guard to match FrameBlock/FramedBlock.
            // During piston movement, blocks are temporarily removed and re-placed.
            // Triggering FrameActivation.markDirty here would cause unnecessary
            // frame network recalculations mid-move and could deactivate frames
            // that are still part of the moving group.
            if (!level.isClientSide() && !movedByPiston) {
                FrameActivation.markDirty(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * The one way in for neighbour changes. A block a piston has just set down ignores them until
     * MachineLanding has handed it to {@link #afterLanding}: the blocks moved with it are still
     * landing around it, and its own saved data may not be back yet. Subclasses say what they do
     * about a neighbour change in {@link #onNeighborChanged}.
     */
    @Override
    public final void neighborChanged(BlockState state, Level level, BlockPos pos,
                                       Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        if (!level.isClientSide() && MachineLanding.isSettling(level, pos)) return;
        onNeighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
    }

    /** What this block does when something beside it changes (a lever flipped, a block placed or gone). */
    protected void onNeighborChanged(BlockState state, Level level, BlockPos pos,
                                     Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide()) {
            FrameActivation.markDirty(level, pos);
        }
    }

    /**
     * Called once by MachineLanding after a piston move, when this block and everything moved with it
     * are down and have their data back. What the block knew of its input before the move is in its
     * block entity, untouched; the world around it is as it will stay. The default is the block's
     * ordinary look at its neighbours, so a signal standing where it landed is a signal that has come
     * on, one left behind is a signal that has gone, and a source that moved along is no change.
     * Override only for something the ordinary look cannot know (and call super).
     */
    protected void afterLanding(BlockState state, Level level, BlockPos pos, MachineFrameBlockEntity be) {
        neighborChanged(state, level, pos, this, pos, false);
        // A block that watches only its input side while it is on (a Repeater, a Transformer) turns
        // off if that side is empty here; a signal on another side is then news to it.
        ThreadLocal<BlockPos> guard = inputReadGuard();
        net.minecraft.core.Direction input = be.getInputFace();
        if (guard != null && input != null && getRedstoneOutput(level.getBlockState(pos)) > 0
                && MachineRedstoneHelper.getIncomingSignalFromFace(level, pos, input, guard) <= 0) {
            MachineLanding.lookAgainWhenOff(level, pos);
        }
    }

    /**
     * For a block whose output simply follows its input side: the marker its getSignal checks so
     * that it does not read its own output back. Null (the default) for every other block.
     */
    @Nullable
    protected ThreadLocal<BlockPos> inputReadGuard() {
        return null;
    }

    /**
     * Handles specialization swap on placement. Machine blocks placed with
     * a specialization item in their BE will swap to the correct block type.
     * Shared by MachineFrameBlock, MachineTrackBlock, and MachineTrolleyBlock.
     */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                             @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MachineFrameBlockEntity machineEntity) {
                ItemStack stored = machineEntity.getSpecializationItem();
                if (!stored.isEmpty()) {
                    MachineSwapHelper.checkAndSwap(level, pos, stored);
                }
            }
        }
    }

    // ========================================================================
    // DROPS
    // ========================================================================

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = super.getDrops(state, builder);
        if (MachineSwapHelper.isSwapping()) return drops;

        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof MachineFrameBlockEntity machineEntity
                && !machineEntity.getSpecializationItem().isEmpty()) {
            drops.clear();
            drops.add(createDropStack(machineEntity, builder));
            return drops;
        }

        // Destroyed while a piston was moving it: drop what it carries, once. Standing still, the
        // block's item carries the slot's item and onRemove spills the rest (a Storage's nine
        // slots, a pipe's item in transit, an Engine's fuel). A moving block has no onRemove of
        // ours, so the rest is dropped here too.
        if (com.ideomancer.ideomod.block.movement.MovingBlockEntityData.takeCarriedForDrops(state, builder)
                instanceof MachineFrameBlockEntity carried) {
            if (!carried.getSpecializationItem().isEmpty()) {
                drops.clear();
                drops.add(createDropStack(carried, builder));
            }
            for (int slot = 1; slot < carried.getContainerSize(); slot++) {
                ItemStack held = carried.getItem(slot);
                if (!held.isEmpty()) drops.add(held);
            }
        }
        return drops;
    }

    /**
     * This block's item for a block that is dropping: it carries the slot's item and nothing else.
     * {@code be} is the block's own block entity, or (destroyed in mid-move) one made from what the
     * moving block carried, which is not in the world.
     */
    protected ItemStack createDropStack(MachineFrameBlockEntity be, LootParams.Builder builder) {
        return MachineSwapHelper.createDrop(this, be);
    }

    /**
     * Creative middle-click. Uses registry lookup (not BE read) because
     * this runs client-side where the BE inventory isn't synced.
     */
    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target,
                                        BlockGetter level, BlockPos pos, Player player) {
        return MachineSwapHelper.createCloneStack(this);
    }
}
