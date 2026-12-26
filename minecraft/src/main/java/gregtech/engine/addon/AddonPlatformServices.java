package gregtech.engine.addon;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonFluids;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.api.addon.platform.AddonTool;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialKey;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PlainFluidTank;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.energy.EnergyBlockDefaults;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.machine.runtime.DefaultMachineRuntime;
import gregtech.engine.machine.runtime.DefaultPlainFluidTank;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Installs the shared platform addon entry. */
public final class AddonPlatformServices extends AddonPlatform {
    private AddonPlatformServices() {}

    public static void bind() {
        AddonPlatform.bind(new AddonPlatformServices());
    }

    @Override
    public MachineRuntime openMachine(BlockEntity owner, MachineEffects effects) {
        return new DefaultMachineRuntime(owner, effects);
    }

    @Override
    public PlainFluidTank plainFluidTank(PartContext context, long capacity) {
        return new DefaultPlainFluidTank(context, capacity);
    }

    @Override
    public CompoundTag saveMachineItem(ItemStack stack, HolderLookup.Provider lookup) {
        // Keep the full count separate from the native byte / bounded component codec.
        var encoded = new CompoundTag();
        if (!stack.isEmpty()) {
            encoded.putInt("count", stack.getCount());
            encoded.put("stack", NbtCompat.saveItem(stack.copyWithCount(1), lookup));
        }
        return encoded;
    }

    @Override
    public ItemStack readMachineItem(CompoundTag tag, HolderLookup.Provider lookup) {
        if (tag.isEmpty()) return ItemStack.EMPTY;
        int count = tag.getInt("count");
        if (count <= 0) throw new IllegalArgumentException("Invalid machine item count");
        var item = NbtCompat.readItem(tag.getCompound("stack").copy(), lookup);
        if (item.isEmpty()) throw new IllegalArgumentException("Missing or invalid machine item");
        item.setCount(count);
        // Native readers can silently discard unknown fields, invalid components or capabilities.
        if (!tag.equals(saveMachineItem(item, lookup)))
            throw new IllegalArgumentException("Cannot restore machine item losslessly");
        return item;
    }

    @Override
    public java.util.List<gregtech.api.addon.platform.StructureProblem> diagnoseStructure(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server))
            return java.util.List.of(new gregtech.api.addon.platform.StructureProblem.Unavailable(pos));
        if (!server.getServer().isSameThread())
            throw new IllegalStateException("Structure diagnosis requires the server thread");
        if (!level.hasChunkAt(pos))
            return java.util.List.of(new gregtech.api.addon.platform.StructureProblem.Unloaded(pos));
        var entity = level.getBlockEntity(pos);
        if (!(entity instanceof gregtech.engine.multiblock.tracking.TrackedMultiblock)) {
            var owner = gregtech.engine.multiblock.tracking.WorldStructureClaims.owner(server, pos);
            if (owner == null) {
                var reserved = gregtech.engine.multiblock.tracking.WorldStructureClaims.table(server)
                        .reservedOwner(pos.asLong());
                if (reserved != null) owner = BlockPos.of(reserved);
            }
            if (owner != null) {
                if (!level.hasChunkAt(owner))
                    return java.util.List.of(new gregtech.api.addon.platform.StructureProblem.Unloaded(owner));
                entity = level.getBlockEntity(owner);
            }
        }
        return entity instanceof gregtech.engine.multiblock.tracking.TrackedMultiblock machine
                ? gregtech.engine.multiblock.tracking.StructureDiagnostic.inspect(machine)
                : java.util.List.of(new gregtech.api.addon.platform.StructureProblem.Unavailable(pos));
    }

    @Override
    public net.minecraft.network.chat.Component describeStructureProblem(
            gregtech.api.addon.platform.StructureProblem problem) {
        return gregtech.engine.multiblock.tracking.StructureDiagnostic.describe(problem);
    }

    @Override
    public void structureChanged(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server))
            throw new IllegalArgumentException("Structure notifications require a server level");
        if (!server.getServer().isSameThread())
            throw new IllegalStateException("Structure notifications require the server thread");
        gregtech.engine.multiblock.tracking.StructureWatchIndex.touch(server, pos);
    }

    @Override
    public ItemStack stack(String prefix, String material, int count) {
        if (prefix == null || material == null || count <= 0) return ItemStack.EMPTY;
        MaterialPrefix form = PrefixRegistry.byName(prefix);
        if (form == null) return ItemStack.EMPTY;
        GTMaterial resolved = GTMaterialRegistry.get(material);
        if (!resolved.isValid()) return ItemStack.EMPTY;
        ItemStack stack = GTItems.getStack(form, resolved, count);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    @Override
    public ItemStack selectorTag(int configuration) {
        Item item = GTTechnological.selectorTag(configuration);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    @Override
    public java.util.Optional<MaterialKey> toolHead(ItemStack stack) {
        GTMaterial head;
        if (stack.getItem() instanceof gregtech.content.item.ElectricToolItem electric) {
            if (!electric.hasHead(stack)) return java.util.Optional.empty();
            head = electric.headMaterial(stack);
        } else if (stack.getItem() instanceof gregtech.content.item.GTToolItem) head = GTToolHelper.getHead(stack);
        else return java.util.Optional.empty();
        return head.isValid()
                ? java.util.Optional.of(new MaterialKey(head.resolve().getName()))
                : java.util.Optional.empty();
    }

    @Override
    public void visitMaterialProducts(java.util.function.BiConsumer<MaterialKey, ItemStack> visitor) {
        gregtech.content.registry.GTFluidPipes.all()
                .forEach(h -> product(visitor, h.get().spec().material(), h.get()));
        gregtech.content.registry.GTItemPipes.all()
                .forEach(h -> product(visitor, h.get().spec().material(), h.get()));
        gregtech.content.registry.AddonPipeRegistration.fluidBlocks()
                .forEach(pipe -> product(visitor, pipe.spec().material(), pipe));
        gregtech.content.registry.AddonPipeRegistration.itemBlocks()
                .forEach(pipe -> product(visitor, pipe.spec().material(), pipe));
        gregtech.content.registry.GTWires.all()
                .forEach(h -> product(visitor, h.get().spec().material(), h.get()));
        gregtech.content.registry.GTSignalWires.all()
                .forEach(h -> product(visitor, h.get().material(), h.get()));
    }

    private static void product(
            java.util.function.BiConsumer<MaterialKey, ItemStack> visitor,
            GTMaterial material,
            net.minecraft.world.level.ItemLike product) {
        visitor.accept(new MaterialKey(material.resolve().getName()), new ItemStack(product));
    }

    @Override
    public boolean matchesTool(ItemStack stack, AddonTool tool) {
        return stack != null && tool != null && GTToolHelper.matchesTool(stack, GTToolType.valueOf(tool.name()));
    }

    @Override
    public void damageTool(ItemStack stack, int amount, LivingEntity user, EquipmentSlot slot) {
        if (stack == null || slot == null) return;
        GTToolHelper.damageForUse(stack, amount, user, slot);
    }

    @Override
    public long inject(EnergyBlock block, EnergyType energy, Direction side, long size, long amount, boolean execute) {
        if (block instanceof IEnergyBlock nativeBlock) {
            if (!GregTechTags.Energy.isKnown(energy)) return 0;
            return nativeBlock.doEnergyInjection(energy, side, size, amount, execute);
        }
        return EnergyBlockDefaults.doEnergyInjection(block, energy, side, size, amount, execute);
    }

    @Override
    public long extract(EnergyBlock block, EnergyType energy, Direction side, long size, long amount, boolean execute) {
        if (block instanceof IEnergyBlock nativeBlock) {
            if (!GregTechTags.Energy.isKnown(energy)) return 0;
            return nativeBlock.doEnergyExtraction(energy, side, size, amount, execute);
        }
        return EnergyBlockDefaults.doEnergyExtraction(block, energy, side, size, amount, execute);
    }

    @Override
    public GregTechMaterials.StackComposition composition(ItemStack stack) {
        var data = ItemMaterialRegistry.get(stack).orElse(null);
        if (data == null || data.components().isEmpty()) return GregTechMaterials.StackComposition.EMPTY;
        String prefix = data.prefix() == null ? "" : data.prefix().getName();
        if (prefix.isEmpty()
                && stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
                && blockItem.getBlock() instanceof gregtech.content.block.MaterialBlockLike like
                && like.prefix() != null) prefix = like.prefix().compositionName();
        var units = new ArrayList<GregTechMaterials.Component>();
        for (var component : data.components()) {
            if (component.material() == null || !component.material().isValid() || component.amount() <= 0) continue;
            units.add(new GregTechMaterials.Component(
                    component.material().resolve().getName(), component.amount()));
        }
        return GregTechMaterials.StackComposition.of(prefix, units);
    }

    @Override
    public AddonFluidStack fluid(String name, AddonFluids.Kind kind, int millibuckets) {
        FluidAmount resolved = resolveFluid(name, kind, millibuckets);
        return resolved.isEmpty() ? AddonFluidStack.EMPTY : AddonFluidStack.of(resolved.fluid(), resolved.amountInt());
    }

    private static FluidAmount resolveFluid(String name, AddonFluids.Kind kind, int millibuckets) {
        if (name == null || kind == null || millibuckets <= 0) return FluidAmount.EMPTY;
        if (kind == AddonFluids.Kind.STILL) {
            return GTFluids.amount(name, millibuckets);
        }
        if ("Water".equals(name)) return FluidAmount.of(Fluids.FLOWING_WATER, millibuckets);
        RegisteredFluids.FluidEntry entry = RegisteredFluids.get(name);
        if (entry == null) return FluidAmount.EMPTY;
        if (entry.isVanillaLava()) return FluidAmount.of(Fluids.FLOWING_LAVA, millibuckets);
        var fluid = GTFluids.flowingFluid(name);
        return fluid == null ? FluidAmount.EMPTY : FluidAmount.of(fluid, millibuckets);
    }

    @Override
    public AddonRecipes.RecipeMap map(String name) {
        RecipeMap map = name == null ? null : RecipeMap.RECIPE_MAPS.get(name);
        return map == null ? null : new AddonRecipeMap(map);
    }

    @Override
    public boolean gas(Fluid fluid) {
        return FluidHazards.isGas(fluid);
    }

    @Override
    public boolean acid(Fluid fluid) {
        return FluidHazards.isAcid(fluid);
    }

    @Override
    public boolean plasma(Fluid fluid) {
        return FluidHazards.isPlasma(fluid);
    }

    @Override
    public boolean magic(Fluid fluid) {
        return FluidHazards.isMagic(fluid);
    }

    @Override
    public boolean simple(Fluid fluid) {
        return FluidHazards.isSimple(fluid);
    }

    @Override
    public int hashItemStack(ItemStack stack) {
        return StackCompat.hashItem(stack);
    }
}
