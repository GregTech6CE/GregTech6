package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import gregtech.engine.tool.ToolInteractions;
import gregtech.util.GTPlacementCode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;

/** Highlights exactly the cells selected by the server's face resolver; invalid rotations are red. */
final class ToolFaceOverlay {
    private ToolFaceOverlay() {}

    private static final float[] EDGES = {-0.5F, -0.25F, 0.25F, 0.5F};

    record Cell(int u, int v) {}

    record SelectionHighlight(
            Direction selected, boolean valid, List<Cell> cells, float r, float g, float b, float a) {}

    static void drawSelection(PoseStack poses, VertexConsumer out, BlockHitResult hit, boolean valid) {
        drawSelectionHighlight(poses, out, hit.getDirection(), selection(hit, valid));
    }

    static SelectionHighlight selection(BlockHitResult hit, boolean valid) {
        return cellSelection(hit.getDirection(), ToolInteractions.selectedFace(hit), valid);
    }

    static SelectionHighlight cellSelection(Direction face, Direction selected, boolean valid) {
        var cells = new ArrayList<Cell>(4);
        for (int u = 0; u < 3; u++) {
            for (int v = 0; v < 3; v++) {
                float[] center = point(face, (EDGES[u] + EDGES[u + 1]) / 2, (EDGES[v] + EDGES[v + 1]) / 2);
                Direction cell =
                        GTPlacementCode.getSideWrenching(face, center[0] + .5F, center[1] + .5F, center[2] + .5F);
                if (cell == selected) {
                    cells.add(new Cell(u, v));
                }
            }
        }
        return new SelectionHighlight(selected, valid, List.copyOf(cells), valid ? .2F : 1F, valid ? 1F : .2F, .2F, 1F);
    }

    private static void drawSelectionHighlight(
            PoseStack poses, VertexConsumer out, Direction face, SelectionHighlight highlight) {
        for (Cell cell : highlight.cells()) {
            float[][] corners = {
                point(face, EDGES[cell.u()], EDGES[cell.v()]),
                point(face, EDGES[cell.u() + 1], EDGES[cell.v()]),
                point(face, EDGES[cell.u() + 1], EDGES[cell.v() + 1]),
                point(face, EDGES[cell.u()], EDGES[cell.v() + 1])
            };
            for (int i = 0; i < 4; i++) {
                float[] a = corners[i], b = corners[(i + 1) % 4];
                GTRenderHelper.line(
                        out,
                        poses.last().pose(),
                        poses.last().normal(),
                        highlight.r(),
                        highlight.g(),
                        highlight.b(),
                        highlight.a(),
                        a[0],
                        a[1],
                        a[2],
                        b[0],
                        b[1],
                        b[2]);
            }
        }
    }

    private static float[] point(Direction face, float u, float v) {
        float normal = face.getAxisDirection().getStep() * .504F;
        return switch (face.getAxis()) {
            case X -> new float[] {normal, v, u};
            case Y -> new float[] {u, normal, v};
            case Z -> new float[] {u, v, normal};
        };
    }
}
