package gregtech.platform.neoforge.client;

import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.client.ClientPackFacade;
import gregtech.client.ClientModelBootstrap;
import gregtech.client.ClientRegistrar;
import gregtech.client.ClientRegistration;
import gregtech.client.FluidAppearance;
import gregtech.client.OrthogonalMachineModelLoader;
import gregtech.client.SharedInventoryModelPack;
import gregtech.content.data.RegisteredFluids;
import gregtech.engine.mod.GregTechIdentity;
import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Thin NeoForge 1.21.1 mod-bus client bridge delegating all registrations to shared modules. */
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, value = Dist.CLIENT)
public final class NeoForgeClientBootstrap {
    private NeoForgeClientBootstrap() {}

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        ClientRegistration.registerBlockColors(event::register);
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        ClientRegistration.registerItemColors(new ClientRegistrar.ItemColors() {
            @Override
            public void registerRgb(ItemColor rgb, ItemLike... items) {
                event.register(ClientRegistrar.opaqueRgb(rgb), items);
            }

            @Override
            public void registerArgb(ItemColor argb, ItemLike... items) {
                event.register(argb, items);
            }
        });
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        ClientRegistration.registerRenderers(new ClientRegistrar.Renderers() {
            @Override
            public <T extends BlockEntity> void blockEntity(
                    BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> provider) {
                event.registerBlockEntityRenderer(type, provider);
            }

            @Override
            public <T extends Entity> void entity(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
                event.registerEntityRenderer(type, provider);
            }
        });
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        ClientRegistration.registerScreens(new ClientRegistrar.Screens() {
            @Override
            public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(
                    MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
                event.register(type, factory);
            }
        });
    }

    @SubscribeEvent
    public static void registerExtensions(RegisterClientExtensionsEvent event) {
        ClientRegistration.registerExtensions(new ClientRegistrar.Extensions() {
            @Override
            public void itemRenderer(Supplier<BlockEntityWithoutLevelRenderer> renderer, ItemLike... items) {
                Item[] raw = Arrays.stream(items).map(ItemLike::asItem).toArray(Item[]::new);
                if (raw.length == 0) return;
                event.registerItem(
                        new IClientItemExtensions() {
                            @Override
                            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                                return renderer.get();
                            }
                        },
                        raw);
            }

            @Override
            public void fluidVisual(ResourceLocation fluidTypeId, RegisteredFluids.FluidEntry entry) {
                FluidType type = NeoForgeRegistries.FLUID_TYPES.get(fluidTypeId);
                if (type == null) return;
                event.registerFluidType(
                        new IClientFluidTypeExtensions() {
                            @Override
                            public ResourceLocation getStillTexture() {
                                return FluidAppearance.appearance(entry).texture();
                            }

                            @Override
                            public ResourceLocation getFlowingTexture() {
                                return getStillTexture();
                            }

                            @Override
                            public int getTintColor() {
                                return FluidAppearance.appearance(entry).tint();
                            }
                        },
                        type);
            }
        });
    }

    @SubscribeEvent
    public static void registerTooltipFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        ClientRegistration.registerTooltipFactories(new ClientRegistrar.TooltipFactories() {
            @Override
            public <T extends TooltipComponent> void register(
                    Class<T> type, Function<? super T, ? extends ClientTooltipComponent> factory) {
                event.register(type, factory);
            }
        });
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        ClientRegistration.registerReloadListeners(event::registerReloadListener);
    }

    @SubscribeEvent
    public static void registerItemDecorations(RegisterItemDecorationsEvent event) {
        ClientRegistration.registerItemDecorations((item, decorator) -> event.register(item, decorator::render));
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        ClientRegistration.clientSetup(new ClientRegistrar.ClientSetup() {
            @Override
            public void renderLayer(Block block, RenderType renderType) {
                ItemBlockRenderTypes.setRenderLayer(block, renderType);
            }

            @Override
            public void renderLayer(Fluid fluid, RenderType renderType) {
                ItemBlockRenderTypes.setRenderLayer(fluid, renderType);
            }

            @Override
            public void enqueueWork(Runnable work) {
                event.enqueueWork(work);
            }
        });
    }

    @SubscribeEvent
    public static void registerPackFinders(AddPackFindersEvent event) {
        SharedInventoryModelPack.addPack(event.getPackType(), event::addRepositorySource);
    }

    @SubscribeEvent
    public static void registerAdditional(ModelEvent.RegisterAdditional event) {
        ClientModelBootstrap.registerAdditional(
                id -> event.register(new ModelResourceLocation(id, ModelResourceLocation.STANDALONE_VARIANT)));
    }

    @SubscribeEvent
    public static void registerGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
        var registrar = ClientPackFacade.geometryRegistrar(event);
        OrthogonalMachineModelLoader.loaders(registrar);
        SharedInventoryModelPack.loaders(registrar);
    }

    @SubscribeEvent
    public static void modifyBakingResult(ModelEvent.ModifyBakingResult event) {
        ClientModelBootstrap.modifyBakingResult(BakedModelMap.of(event.getModels()));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void modifyBakingResultLow(ModelEvent.ModifyBakingResult event) {
        ClientModelBootstrap.modifyBakingResultLow(BakedModelMap.of(event.getModels()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void modifyBakingResultLowest(ModelEvent.ModifyBakingResult event) {
        ClientModelBootstrap.modifyBakingResultLowest(BakedModelMap.of(event.getModels()));
    }
}
