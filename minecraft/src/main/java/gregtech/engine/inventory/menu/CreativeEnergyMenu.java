package gregtech.engine.inventory.menu;

import gregtech.content.blockentity.energy.CreativeEnergyBlockEntity;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.energy.CreativeEnergySpec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Configuration menu for any of the 9 Creative Energy Producers (no inventory slots).
 *
 * <p>Minecraft's {@code ClientboundContainerSetDataPacket} truncates each {@link ContainerData}
 * slot to a 16-bit {@code short}, so the 64-bit rate is split across four unsigned 16-bit slots
 * to avoid overflow or sign-extension corruption at rates >= 32,768.</p>
 */
public final class CreativeEnergyMenu extends AbstractContainerMenu {
    private static final int DATA_RATE_0 = 0;
    private static final int DATA_RATE_1 = 1;
    private static final int DATA_RATE_2 = 2;
    private static final int DATA_RATE_3 = 3;
    private static final int DATA_PACKETS = 4;
    private static final int DATA_ENABLED = 5;
    private static final int DATA_EXTERNAL_LOCK = 6;
    private static final int DATA_COUNT = 7;

    private final @Nullable CreativeEnergyBlockEntity producer;
    private final CreativeEnergySpec spec;
    private final ContainerData data;

    public CreativeEnergyMenu(int id, Inventory inventory, BlockPos pos) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(pos) instanceof CreativeEnergyBlockEntity be ? be : null);
    }

    public CreativeEnergyMenu(int id, Inventory inventory, @Nullable CreativeEnergyBlockEntity producer) {
        super(GTMenuTypes.CREATIVE_ENERGY.get(), id);
        this.producer = producer;
        this.spec = producer != null ? producer.spec() : CreativeEnergySpec.EU;
        if (producer != null && producer.getLevel() != null && !producer.getLevel().isClientSide) {
            this.data = new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case DATA_RATE_0 -> (int) (producer.rate() & 0xFFFFL);
                        case DATA_RATE_1 -> (int) ((producer.rate() >>> 16) & 0xFFFFL);
                        case DATA_RATE_2 -> (int) ((producer.rate() >>> 32) & 0xFFFFL);
                        case DATA_RATE_3 -> (int) ((producer.rate() >>> 48) & 0xFFFFL);
                        case DATA_PACKETS -> producer.packets();
                        case DATA_ENABLED -> producer.isEnabled() ? 1 : 0;
                        case DATA_EXTERNAL_LOCK -> producer.isExternallyControlled() ? 1 : 0;
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {}

                @Override
                public int getCount() {
                    return DATA_COUNT;
                }
            };
        } else {
            SimpleContainerData clientData = new SimpleContainerData(DATA_COUNT);
            long initRate = producer != null ? producer.rate() : spec.defaultRate();
            int initPackets = producer != null ? producer.packets() : spec.defaultPackets();
            boolean initEnabled = producer == null || producer.isEnabled();
            boolean initLocked = producer != null && producer.isExternallyControlled();
            clientData.set(DATA_RATE_0, (int) (initRate & 0xFFFFL));
            clientData.set(DATA_RATE_1, (int) ((initRate >>> 16) & 0xFFFFL));
            clientData.set(DATA_RATE_2, (int) ((initRate >>> 32) & 0xFFFFL));
            clientData.set(DATA_RATE_3, (int) ((initRate >>> 48) & 0xFFFFL));
            clientData.set(DATA_PACKETS, initPackets);
            clientData.set(DATA_ENABLED, initEnabled ? 1 : 0);
            clientData.set(DATA_EXTERNAL_LOCK, initLocked ? 1 : 0);
            this.data = clientData;
        }
        addDataSlots(this.data);
    }

    public CreativeEnergySpec spec() {
        return spec;
    }

    public long rate() {
        long synced = (data.get(DATA_RATE_0) & 0xFFFFL)
                | ((data.get(DATA_RATE_1) & 0xFFFFL) << 16)
                | ((data.get(DATA_RATE_2) & 0xFFFFL) << 32)
                | ((data.get(DATA_RATE_3) & 0xFFFFL) << 48);
        return synced > 0L ? synced : (producer != null ? producer.rate() : spec.defaultRate());
    }

    public int packets() {
        int synced = data.get(DATA_PACKETS) & 0xFFFF;
        return synced > 0 ? synced : (producer != null ? producer.packets() : spec.defaultPackets());
    }

    public boolean isEnabled() {
        return data.get(DATA_ENABLED) != 0;
    }

    public boolean isExternallyControlled() {
        return data.get(DATA_EXTERNAL_LOCK) != 0;
    }

    /**
     * Server-authoritative creative-only parameter update. Only modifies rate and packet count,
     * preserving the machine's live enabled state against concurrent toggles.
     */
    public boolean tryUpdateParams(Player player, long newRate, int newPackets) {
        if (producer == null || !stillValid(player) || !player.getAbilities().instabuild) return false;
        producer.applyParams(newRate, newPackets);
        return true;
    }

    /**
     * Server-authoritative enabled-state toggle allowed for survival and creative players unless
     * an external controller cover owns the state. Preserves live rate and packet count.
     */
    public boolean trySetEnabled(Player player, boolean newEnabled) {
        if (producer == null || !stillValid(player) || producer.isExternallyControlled()) return false;
        producer.setEnabled(newEnabled);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return producer != null
                && !producer.isRemoved()
                && producer.getLevel() == player.level()
                && player.distanceToSqr(producer.getBlockPos().getCenter()) <= 64.0D;
    }
}
