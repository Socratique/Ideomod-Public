package com.ideomancer.ideomod.client.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The inside of a Hollowstone's shell: six faces just within the block, looking inward.
 *
 * WHY: the shell is a plain cube whose texture has a square hole in the middle of each side, and
 * the game does not draw the back of a face. With glass (or ice, slime, leaves) inside, a look
 * through one hole went through the inner block and out through the far side of the shell, so the
 * block read as see-through. These faces are the far side's back: drawn with the Hollowstone
 * texture, darkened, they are what is seen behind the inner block (the Ideomancer, 2026-11-25).
 *
 * This class is only the geometry and the test for when the faces are wanted. It uses nothing
 * from the client, so the game tests can check it; HollowstoneRenderer does the drawing.
 *
 * WHERE: the shell's faces are at 0 and 1; the inner block is drawn 0.998 of full size, its faces
 * at 0.001 and 0.999. The inside faces sit between the two, at 0.0005 and 0.9995. They also face
 * the other way from both neighbours (the shell and the inner block face outward), so from any
 * viewpoint a neighbour and an inside face are never both drawn on top of each other.
 *
 * WHICH WAY ROUND: the game draws a face only when its corners run counter-clockwise on screen,
 * and vanilla's cube faces list theirs so that (c1 - c0) x (c2 - c0) points out of the block.
 * The corners here are listed so that this cross product points INTO the block: the face on the
 * east side is drawn for a viewer to its west, that is, from within the block or from outside
 * through the west hole.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class HollowstoneInsideFaces {

    /** How far inside the shell the faces sit, in blocks: halfway to the inner block's own faces. */
    public static final float INSET = 0.0005f;

    /** Brightness of the Hollowstone texture on the inside faces (1 = as on the outside). */
    public static final float SHADE = 0.45f;

    /** A corner of an inside face: its place in the block (0..1) and in the texture (0..1, v down). */
    public record Corner(float x, float y, float z, float u, float v) {}

    private static final Corner[][] CORNERS = new Corner[6][];

    static {
        for (Direction side : Direction.values()) {
            CORNERS[side.get3DDataValue()] = build(side);
        }
    }

    private HollowstoneInsideFaces() {}

    /**
     * The four corners of the inside face on that side of the block, in drawing order
     * (counter-clockwise for a viewer inside the block). Do not change the array.
     */
    public static Corner[] corners(Direction side) {
        return CORNERS[side.get3DDataValue()];
    }

    /**
     * True if this inner block lets the far side of the shell be seen through it, so the inside
     * faces are wanted. "Solid render" is the game's own test for a block that hides everything
     * behind it (it can occlude, and its occlusion shape is the whole cube): glass, ice, slime,
     * leaves and the like fail it.
     */
    public static boolean wantedFor(BlockState inner) {
        return !inner.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static Corner[] build(Direction side) {
        // n: out of the block through this side. A viewer inside looks along n at this face.
        float nx = side.getStepX(), ny = side.getStepY(), nz = side.getStepZ();
        // t: "up" for that viewer. r: the viewer's "right" = n x t (looking along n with t up).
        float tx = 0, ty = side.getAxis().isVertical() ? 0 : 1, tz = side.getAxis().isVertical() ? 1 : 0;
        float rx = ny * tz - nz * ty, ry = nz * tx - nx * tz, rz = nx * ty - ny * tx;

        float half = 0.5f - INSET;
        // bottom-left, bottom-right, top-right, top-left as that viewer sees them: counter-clockwise
        int[][] order = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        Corner[] corners = new Corner[4];
        for (int i = 0; i < 4; i++) {
            int right = order[i][0], up = order[i][1];
            corners[i] = new Corner(
                    0.5f + nx * half + rx * right * half + tx * up * half,
                    0.5f + ny * half + ry * right * half + ty * up * half,
                    0.5f + nz * half + rz * right * half + tz * up * half,
                    right < 0 ? 0f : 1f,
                    up < 0 ? 1f : 0f);
        }
        return corners;
    }
}
