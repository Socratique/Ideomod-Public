package com.ideomancer.ideomod.client.render;

import com.ideomancer.ideomod.block.HollowstoneBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * BlockEntityRenderer for Hollowstone blocks.
 *
 * Simplified version of FramedBlockRenderer — cosmetic only.
 * Only renders when FILLED=true. Renders the inner block in the state it was put in with
 * (a furnace's facing, a log's axis) at 0.998 scale inside the Hollowstone shell.
 *
 * When the inner block can be seen through (glass, ice, slime, leaves), the inside of the shell
 * is drawn too, dark, so the far side of the block is stone and not a hole: see
 * HollowstoneInsideFaces. The piston transit renderer (PistonMovingBlockEntityRendererMixin)
 * calls renderContents as well, so a moving Hollowstone looks the same.
 *
 * No INNER_STICKY / INNER_LIGHT properties.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class HollowstoneRenderer implements BlockEntityRenderer<HollowstoneBlockEntity> {

    private static final float INNER_SCALE = 0.998f;
    private static final float INNER_OFFSET = (1f - INNER_SCALE) / 2f;

    /** The shell's own texture without the holes (the unfilled Hollowstone's), for the inside faces. */
    private static final ResourceLocation SHELL_TEXTURE =
            new ResourceLocation("ideomod", "block/hollow_stone");

    public HollowstoneRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(HollowstoneBlockEntity be, float partialTick, PoseStack poseStack,
                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState innerState = be.getInnerState();
        if (innerState == null) return;

        Level level = be.getLevel();
        BlockPos pos = be.getBlockPos();

        int light = sampleBestLight(level, pos, packedLight);

        renderContents(innerState, poseStack, bufferSource, light, packedOverlay);
    }

    /**
     * Draws what is inside a Hollowstone shell whose corner is at the pose's origin: the inner
     * block, and the dark inside of the shell if the inner block can be seen through.
     */
    public static void renderContents(BlockState innerState, PoseStack poseStack, MultiBufferSource bufferSource,
                                      int light, int packedOverlay) {
        if (HollowstoneInsideFaces.wantedFor(innerState)) {
            renderInsideFaces(poseStack, bufferSource, light, packedOverlay);
        }

        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();

        poseStack.pushPose();
        poseStack.translate(INNER_OFFSET, INNER_OFFSET, INNER_OFFSET);
        poseStack.scale(INNER_SCALE, INNER_SCALE, INNER_SCALE);

        dispatcher.renderSingleBlock(innerState, poseStack, bufferSource, light, packedOverlay);

        poseStack.popPose();
    }

    /**
     * The six inward-looking faces of HollowstoneInsideFaces, as opaque quads with the shell's
     * texture darkened by vertex colour. The solid block sheet (entity_solid on the block atlas)
     * does not draw the back of a quad, which is what keeps these from covering the inner block:
     * each is seen only from within, or from outside through the hole on the opposite side.
     * The normal handed to the shader points into the block, the way the face looks.
     */
    private static void renderInsideFaces(PoseStack poseStack, MultiBufferSource bufferSource,
                                          int light, int packedOverlay) {
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(SHELL_TEXTURE);
        VertexConsumer consumer = bufferSource.getBuffer(Sheets.solidBlockSheet());
        PoseStack.Pose pose = poseStack.last();
        float shade = HollowstoneInsideFaces.SHADE;

        for (Direction side : Direction.values()) {
            for (HollowstoneInsideFaces.Corner corner : HollowstoneInsideFaces.corners(side)) {
                // a sprite's getU/getV take 0..16 on this version
                consumer.vertex(pose.pose(), corner.x(), corner.y(), corner.z())
                        .color(shade, shade, shade, 1f)
                        .uv(sprite.getU(corner.u() * 16f), sprite.getV(corner.v() * 16f))
                        .overlayCoords(packedOverlay)
                        .uv2(light)
                        .normal(pose.normal(), -side.getStepX(), -side.getStepY(), -side.getStepZ())
                        .endVertex();
            }
        }
    }

    /**
     * Sample the best (brightest) light from all 6 face neighbors.
     * Same approach as FramedBlockRenderer.
     */
    private static int sampleBestLight(Level level, BlockPos pos, int fallbackLight) {
        if (level == null) return fallbackLight;

        int maxBlock = 0;
        int maxSky = 0;

        for (Direction face : Direction.values()) {
            BlockPos neighbor = pos.relative(face);
            maxBlock = Math.max(maxBlock, level.getBrightness(LightLayer.BLOCK, neighbor));
            maxSky = Math.max(maxSky, level.getBrightness(LightLayer.SKY, neighbor));
        }

        return LightTexture.pack(maxBlock, maxSky);
    }
}
