package gregtech.client;

import gregtech.content.data.RegisteredFluids;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluid;

/**
 * Loader-neutral client registration facade implemented by each platform's {@code Dist.CLIENT}
 * bootstrap. Business registration modules target these phase-scoped registrars so dedicated
 * servers never load client classes and shared code contains no loader event types.
 */
public final class ClientRegistrar {
    private ClientRegistrar() {}

    /** Wraps an RGB item color callback as opaque ARGB (ignored on 1.20.1, required on 1.21.1). */
    public static ItemColor opaqueRgb(ItemColor rgb) {
        return (stack, layer) -> 0xFF000000 | (rgb.getColor(stack, layer) & 0xFFFFFF);
    }

    public interface BlockColors {
        void register(BlockColor color, Block... blocks);

        default void registerRgb(int rgb, Block... blocks) {
            register((state, level, pos, layer) -> layer == 0 ? rgb : 0xFFFFFF, blocks);
        }
    }

    public interface ItemColors {
        /** Registers an RGB item tint callback, masking opaque alpha for 1.21.1 compatibility. */
        void registerRgb(ItemColor rgb, ItemLike... items);

        /** Registers an item tint callback that already supplies full ARGB (e.g. fluids, tools). */
        void registerArgb(ItemColor argb, ItemLike... items);

        default void registerRgb(int rgb, ItemLike... items) {
            registerRgb((stack, layer) -> layer == 0 ? rgb : 0xFFFFFF, items);
        }
    }

    public interface Renderers {
        <T extends BlockEntity> void blockEntity(
                BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> provider);

        <T extends Entity> void entity(EntityType<? extends T> type, EntityRendererProvider<T> provider);
    }

    public interface Screens {
        <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(
                MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory);
    }

    public interface Extensions {
        /**
         * Registers a custom {@link BlockEntityWithoutLevelRenderer} for the given items on
         * platforms that use {@code RegisterClientExtensionsEvent} (1.21.1 NeoForge). On 1.20.1
         * Forge this is a no-op because {@code Item#initializeClient} binds the renderer directly.
         */
        void itemRenderer(Supplier<BlockEntityWithoutLevelRenderer> renderer, ItemLike... items);

        /**
         * Registers client fluid appearance extensions on platforms that use
         * {@code RegisterClientExtensionsEvent} (1.21.1 NeoForge). On 1.20.1 Forge this is a no-op
         * because {@code FluidType#initializeClient} binds the extension directly.
         */
        void fluidVisual(ResourceLocation fluidTypeId, RegisteredFluids.FluidEntry entry);
    }

    public interface ClientSetup {
        void renderLayer(Block block, RenderType renderType);

        void renderLayer(Fluid fluid, RenderType renderType);

        void enqueueWork(Runnable work);
    }

    public interface TooltipFactories {
        <T extends TooltipComponent> void register(
                Class<T> type, Function<? super T, ? extends ClientTooltipComponent> factory);
    }

    public interface ReloadListeners {
        void register(PreparableReloadListener listener);
    }

    @FunctionalInterface
    public interface ItemOverlay {
        boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y);
    }

    public interface ItemDecorators {
        void register(ItemLike item, ItemOverlay decorator);
    }
}
