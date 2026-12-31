package gregtech.api.addon.platform.internal;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonFluids;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.api.addon.platform.AddonTool;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.addon.platform.StructureProblem;
import gregtech.api.energy.EnergyType;
import gregtech.api.internal.InstalledService;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.MaterialForm;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/** Installed by GregTech before material initialization. Only the platform facades use this bridge. */
@ApiStatus.Internal
public abstract class AddonPlatform {
    private static final InstalledService<AddonPlatform> HOST = new InstalledService<>();

    public static void bind(AddonPlatform implementation) {
        HOST.bind(implementation, "addon platform services", "GregTech addon platform API is already installed");
    }

    public static AddonPlatform get() {
        return HOST.get("GregTech addon platform API is not installed");
    }

    public abstract void structureChanged(Level level, BlockPos pos);
    public abstract List<StructureProblem> diagnoseStructure(Level level, BlockPos pos);
    public abstract Component describeStructureProblem(StructureProblem problem);

    public abstract ItemStack stack(String prefix, String material, int count);
    public abstract ItemStack selectorTag(int configuration);
    public abstract Optional<MaterialKey> toolHead(ItemStack stack);
    public abstract void visitMaterialProducts(BiConsumer<MaterialKey, ItemStack> visitor);
    public abstract Optional<MaterialForm> formOf(Item item);
    public abstract Optional<MaterialForm> formOf(ItemStack stack);
    public abstract Optional<MaterialForm> usableFormOf(ItemStack stack);
    public abstract boolean isNative(Item item);
    public abstract GregTechMaterials.StackComposition composition(ItemStack stack);
    public abstract boolean matchesTool(ItemStack stack, AddonTool tool);
    public abstract void damageTool(ItemStack stack, int amount, LivingEntity user, EquipmentSlot slot);

    public abstract long inject(EnergyBlock block, EnergyType energy, @Nullable Direction side, long size, long amount, boolean execute);
    public abstract long extract(EnergyBlock block, EnergyType energy, @Nullable Direction side, long size, long amount, boolean execute);

    public abstract AddonFluidStack fluid(@Nullable String name, AddonFluids.@Nullable Kind kind, int millibuckets);
    public abstract boolean gas(Fluid fluid);
    public abstract boolean acid(Fluid fluid);
    public abstract boolean plasma(Fluid fluid);
    public abstract boolean magic(Fluid fluid);
    public abstract boolean simple(Fluid fluid);

    public abstract int hashItemStack(ItemStack stack);

    public abstract AddonRecipes.@Nullable RecipeMap map(String name);
}
