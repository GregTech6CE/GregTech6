package gregtech.client;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import gregtech.bridge.client.VertexCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ToolFaceOverlayTest {
    @ParameterizedTest
    @CsvSource({
        "0.5, 0.5, NORTH, true, 1",
        "0.5, 0.5, SOUTH, false, 1",
        "0.1, 0.5, WEST, true, 1",
        "0.1, 0.5, NORTH, false, 1",
        "0.9, 0.1, SOUTH, true, 4",
        "0.9, 0.1, NORTH, false, 4"
    })
    void highlightsOnlyTheSelectedCoverFace(double x, double y, Direction covered, boolean green, int cells) {
        var hit = new BlockHitResult(new Vec3(x, y, 0), Direction.NORTH, BlockPos.ZERO, false);
        var out = mock(VertexConsumer.class);
        try (var vertices = mockStatic(VertexCompat.class)) {
            ToolFaceOverlay.drawAttachedCoverSelection(new PoseStack(), out, hit, 1 << covered.ordinal());

            vertices.verify(
                    () -> VertexCompat.posColorNormal(
                            eq(out),
                            any(),
                            anyFloat(),
                            anyFloat(),
                            anyFloat(),
                            eq(green ? .2F : 1F),
                            eq(green ? 1F : .2F),
                            eq(.2F),
                            eq(1F),
                            anyFloat(),
                            anyFloat(),
                            anyFloat()),
                    times(cells * 8));
            vertices.verifyNoMoreInteractions();
        }
    }
}
