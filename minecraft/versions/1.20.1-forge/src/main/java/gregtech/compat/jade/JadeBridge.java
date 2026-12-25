package gregtech.compat.jade;

import gregtech.content.blockentity.inventory.DrawerQuadBlockEntity;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import snownee.jade.Jade;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ViewGroup;

/** Thin Jade 11 protocol adapter for 1.20.1 Forge. */
final class JadeBridge {
    private JadeBridge() {}

    static BoxStyle nestedBox() {
        return BoxStyle.DEFAULT;
    }

    static long readFluidAmount(CompoundTag data) {
        return data.getLong("amount");
    }

    static void registerFluidStorage(IWailaCommonRegistration registration, FluidUnitsJadeProvider provider) {
        registration.registerFluidStorage(
                new IServerExtensionProvider<BlockEntity, CompoundTag>() {
                    @Override
                    public ResourceLocation getUid() {
                        return provider.getUid();
                    }

                    @Override
                    public int getDefaultPriority() {
                        return provider.getDefaultPriority();
                    }

                    @Override
                    public List<ViewGroup<CompoundTag>> getGroups(
                            ServerPlayer player, ServerLevel world, BlockEntity entity, boolean showDetails) {
                        return provider.groups(entity);
                    }
                },
                BlockEntity.class);
    }

    static void registerItemStorage(IWailaCommonRegistration registration, DrawerQuadJadeProvider provider) {
        registration.registerItemStorage(
                new IServerExtensionProvider<DrawerQuadBlockEntity, ItemStack>() {
                    @Override
                    public ResourceLocation getUid() {
                        return provider.getUid();
                    }

                    @Override
                    public int getDefaultPriority() {
                        return provider.getDefaultPriority();
                    }

                    @Override
                    public List<ViewGroup<ItemStack>> getGroups(
                            ServerPlayer player, ServerLevel world, DrawerQuadBlockEntity drawer, boolean showDetails) {
                        if (player == null || player.serverLevel() != world || drawer.getLevel() != world) {
                            return List.of();
                        }
                        // Jade 11 does not expose the request's hit result to storage extensions.
                        // Recast the authoritative player sight line using Jade's own viewing range.
                        HitResult hit = player.pick(Math.sqrt(Jade.MAX_DISTANCE_SQR), 1.0F, false);
                        return hit instanceof BlockHitResult blockHit ? provider.groups(drawer, blockHit) : List.of();
                    }
                },
                DrawerQuadBlockEntity.class);
    }
}
