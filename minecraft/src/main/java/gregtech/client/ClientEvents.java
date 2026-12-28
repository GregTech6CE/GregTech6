package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Shared client game-bus event dispatch invoked exclusively by each platform's
 * {@code Dist.CLIENT} game-bus subscriber.
 */
public final class ClientEvents {
    private ClientEvents() {}

    public static void onItemTooltip(ItemStack stack, TooltipFlag flags, List<Component> tooltip) {
        BedrockFlowerTooltips.onItemTooltip(stack, tooltip);
        FluidDisplayTooltips.onItemTooltip(stack, tooltip);
        MaterialTooltipHandler.onItemTooltip(stack, flags, tooltip);
    }

    public static void onItemTooltipLowest(ItemStack stack, List<Component> tooltip) {
        CommonBlockTooltipHandler.onItemTooltip(stack, tooltip);
    }

    public static void onRecipesUpdatedHighest(RecipeManager recipes) {
        gregtech.compat.common.dynamic.DynamicLookupRegistry.global().invalidateCaches();
        MachineRecipeClient.recipes(recipes);
    }

    public static void onRecipesUpdated(RecipeManager recipes) {
        ClientShapelessRecipeTooltipIndexEvents.onRecipesUpdated(recipes);
    }

    public static void onTagsUpdatedHighest(boolean clientPacketReceived) {
        MachineRecipeClient.tags(clientPacketReceived);
    }

    public static boolean shouldMuteSound(@Nullable ResourceLocation soundId) {
        return ConfiguredToolSounds.shouldMute(soundId);
    }

    public static void onClientTickPost() {
        RecipeViewerRefresh.tick();
        SlabPlacementOverlayRenderer.onClientTick();
    }

    public static void onClientDisconnected() {
        RecipeViewerRefresh.disconnected();
    }

    public static boolean shouldCancelBlockHighlight(BlockPos pos) {
        return SlabPlacementOverlayRenderer.shouldCancelBlockHighlight(pos);
    }

    public static void onRenderLevelAfterBlockEntities(PoseStack poseStack, Vec3 cameraPos, Frustum frustum) {
        ComponentCoverFallbackRenderer.render(poseStack, cameraPos, frustum);
    }

    public static void onRenderLevelAfterTranslucentLowest(PoseStack poseStack, Vec3 cameraPos) {
        SlabPlacementOverlayRenderer.onRenderLevel(poseStack, cameraPos);
    }
}
