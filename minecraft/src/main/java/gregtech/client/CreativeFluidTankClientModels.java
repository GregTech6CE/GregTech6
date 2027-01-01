package gregtech.client;

import com.google.common.base.Suppliers;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.registry.GTTanks;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.machine.OrthogonalMachineModels;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Installs the animated rainbow sprite variant for {@code gt6ce:creative_fluid_tank} when locked
 * to {@code gt6ce:rainbowsap}, covering both world rendering ({@link CreativeFluidTankBakedModel})
 * and item/GUI/EMI rendering ({@link ItemOverrides}).
 */
public final class CreativeFluidTankClientModels {
    private static final String BASE_MODEL_PATH = "block/machine/tank_creative";
    private static final String RAINBOW_MODEL_PATH = "block/machine/tank_creative_rainbow";
    private static final String RAINBOW_SPRITE = "gt6ce:block/fluids/rainbowsap";

    private CreativeFluidTankClientModels() {}

    public static void onModifyBakingResult(BakedModelMap models) {
        if (GTTanks.CREATIVE_FLUID_TANK == null || !GTTanks.CREATIVE_FLUID_TANK.isPresent()) return;
        var block = GTTanks.CREATIVE_FLUID_TANK.get();
        ResourceLocation id = Mc.blockId(block);
        if (id == null) return;

        BakedModel worldNormal = models.getState(id, block.defaultBlockState());
        BakedModel itemNormal = models.get(id, "inventory");
        OrthogonalMachineModels.Entry baseSpec = OrthogonalMachineModels.get(BASE_MODEL_PATH);
        if (worldNormal == null || baseSpec == null) return;

        OrthogonalMachineModels.Entry rainbowSpec = rainbowSpec(baseSpec);
        Supplier<BakedModel> rainbowWorld = Suppliers.memoize(() -> OrthogonalMachineBakedModel.bake(
                rainbowSpec,
                Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS),
                BlockModelRotation.X0_Y0,
                null,
                null,
                ItemOverrides.EMPTY,
                worldNormal.useAmbientOcclusion(),
                worldNormal.usesBlockLight()));

        models.putState(id, block.defaultBlockState(), new CreativeFluidTankBakedModel(worldNormal, rainbowWorld));

        if (itemNormal == null) return;
        Supplier<BakedModel> rainbowItem = Suppliers.memoize(() -> BlockItemModelHelper.applyContext(
                rainbowWorld.get(),
                itemNormal.getTransforms(),
                ItemOverrides.EMPTY,
                itemNormal.useAmbientOcclusion(),
                itemNormal.usesBlockLight()));

        ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(
                    BakedModel original,
                    ItemStack stack,
                    @Nullable ClientLevel level,
                    @Nullable LivingEntity entity,
                    int seed) {
                BakedModel delegated = itemNormal.getOverrides().resolve(itemNormal, stack, level, entity, seed);
                if (delegated != itemNormal) return delegated;
                FluidAmount fluid = level != null
                        ? CreativeFluidTankData.read(stack, level.registryAccess())
                        : CreativeFluidTankData.readCurrent(stack);
                if (FluidAppearance.isRainbowFluid(fluid)) {
                    BakedModel resolved = rainbowItem.get();
                    return resolved != null ? resolved : itemNormal;
                }
                return itemNormal;
            }
        };
        models.put(
                id,
                "inventory",
                BlockItemModelHelper.applyContext(
                        itemNormal,
                        itemNormal.getTransforms(),
                        overrides,
                        itemNormal.useAmbientOcclusion(),
                        itemNormal.usesBlockLight()));
    }

    private static OrthogonalMachineModels.Entry rainbowSpec(OrthogonalMachineModels.Entry baseSpec) {
        String[] rainbowFaces = {
            RAINBOW_SPRITE, RAINBOW_SPRITE, RAINBOW_SPRITE, RAINBOW_SPRITE, RAINBOW_SPRITE, RAINBOW_SPRITE
        };
        return new OrthogonalMachineModels.Entry(
                RAINBOW_MODEL_PATH, true, RAINBOW_SPRITE, rainbowFaces, baseSpec.overlay());
    }
}
