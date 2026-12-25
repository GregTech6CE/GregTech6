package gregtech.compat.jade;

import gregtech.content.blockentity.inventory.DrawerQuadBlockEntity;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ViewGroup;

/** Thin Jade 15 protocol adapter for 1.21.1 NeoForge. */
final class JadeBridge {
    private JadeBridge() {}

    static BoxStyle nestedBox() {
        return BoxStyle.getNestedBox();
    }

    static long readFluidAmount(CompoundTag data) {
        var fluid = JadeFluidObject.CODEC
                .parse(NbtOps.INSTANCE, data.get("fluid"))
                .result()
                .orElse(null);
        return fluid == null ? 0 : fluid.getAmount();
    }

    static void registerFluidStorage(IWailaCommonRegistration registration, FluidUnitsJadeProvider provider) {
        registration.registerFluidStorage(
                new IServerExtensionProvider<CompoundTag>() {
                    @Override
                    public ResourceLocation getUid() {
                        return provider.getUid();
                    }

                    @Override
                    public int getDefaultPriority() {
                        return provider.getDefaultPriority();
                    }

                    @Override
                    public List<ViewGroup<CompoundTag>> getGroups(Accessor<?> accessor) {
                        return accessor instanceof BlockAccessor block ? provider.groups(block.getBlockEntity()) : null;
                    }
                },
                BlockEntity.class);
    }

    static void registerItemStorage(IWailaCommonRegistration registration, DrawerQuadJadeProvider provider) {
        registration.registerItemStorage(
                new IServerExtensionProvider<ItemStack>() {
                    @Override
                    public ResourceLocation getUid() {
                        return provider.getUid();
                    }

                    @Override
                    public int getDefaultPriority() {
                        return provider.getDefaultPriority();
                    }

                    @Override
                    public List<ViewGroup<ItemStack>> getGroups(Accessor<?> accessor) {
                        if (!(accessor instanceof BlockAccessor block)
                                || !(block.getBlockEntity() instanceof DrawerQuadBlockEntity drawer)) return null;
                        return provider.groups(drawer, block.getHitResult());
                    }
                },
                DrawerQuadBlockEntity.class);
    }
}
