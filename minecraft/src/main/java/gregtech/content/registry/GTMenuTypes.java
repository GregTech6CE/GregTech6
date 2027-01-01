package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.registry.DeferredRegistry;
import gregtech.content.block.inventory.UsbSwitchBlock;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.inventory.menu.BumbliaryContainerMenu;
import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import gregtech.engine.inventory.menu.CreativeFluidTankMenu;
import gregtech.engine.inventory.menu.DataSwitchMenu;
import gregtech.engine.inventory.menu.FilterMenu;
import gregtech.engine.inventory.menu.GarbageDumpContainerMenu;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import gregtech.engine.inventory.menu.MetalChestMenu;
import gregtech.engine.inventory.menu.StorageContainerMenu;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Shared menu catalog; only the platform menu-type factory differs. */
public final class GTMenuTypes {
    private GTMenuTypes() {}

    public static final DeferredRegistry<MenuType<?>> MENU_TYPES =
            DeferredRegistry.create(Registries.MENU, REGISTRY_NAMESPACE);

    public static final Supplier<MenuType<HopperContainerMenu>> METAL_CHEST = MENU_TYPES.register(
            "metal_chest", () -> create((id, inventory, buffer) -> new MetalChestMenu(id, inventory)));

    public static final Supplier<MenuType<HopperContainerMenu>> STORAGE_15 = MENU_TYPES.register(
            "storage_15", () -> create((id, inventory, buffer) -> new StorageContainerMenu(id, inventory, 15)));
    public static final Supplier<MenuType<HopperContainerMenu>> STORAGE_36 = MENU_TYPES.register(
            "storage_36", () -> create((id, inventory, buffer) -> new StorageContainerMenu(id, inventory, 36)));

    public static final Supplier<MenuType<AdvancedCraftingMenu>> ADVANCED_CRAFTING = MENU_TYPES.register(
            "advanced_crafting", () -> create((id, inventory, buffer) -> new AdvancedCraftingMenu(id, inventory)));

    public static final Supplier<MenuType<BasicMachineContainerMenu>> BASIC_MACHINE =
            MENU_TYPES.register("basic_machine", () -> create(BasicMachineContainerMenu::new));

    public static final Supplier<MenuType<CreativeFluidTankMenu>> CREATIVE_FLUID_TANK = MENU_TYPES.register(
            "creative_fluid_tank",
            () -> create((id, inventory, buffer) -> new CreativeFluidTankMenu(id, inventory, buffer.readBlockPos())));

    public static final Supplier<MenuType<CreativeEnergyMenu>> CREATIVE_ENERGY = MENU_TYPES.register(
            "creative_energy",
            () -> create((id, inventory, buffer) -> new CreativeEnergyMenu(id, inventory, buffer.readBlockPos())));

    public static final Supplier<MenuType<HopperContainerMenu>> GARBAGE_DUMP = MENU_TYPES.register(
            "garbage_dump", () -> create((id, inventory, buffer) -> new GarbageDumpContainerMenu(id, inventory)));

    public static final Supplier<MenuType<FilterMenu>> FILTER = MENU_TYPES.register(
            "filter", () -> create((id, inventory, buffer) -> new FilterMenu(id, inventory, buffer.readBoolean())));

    public static final Supplier<MenuType<DataSwitchMenu>> USB_SWITCH = MENU_TYPES.register(
            "usb_switch",
            () -> create((id, inventory, buffer) -> new DataSwitchMenu(id, inventory, UsbSwitchBlock.Kind.USB)));
    public static final Supplier<MenuType<DataSwitchMenu>> HDD_SWITCH = MENU_TYPES.register(
            "hdd_switch",
            () -> create((id, inventory, buffer) -> new DataSwitchMenu(id, inventory, UsbSwitchBlock.Kind.HDD)));

    /** GT6's bumbliary GUI (36 slots) and the advanced one (20 slots). */
    public static final Supplier<MenuType<BumbliaryContainerMenu>> BUMBLIARY = MENU_TYPES.register(
            "bumbliary", () -> create((id, inventory, buffer) -> new BumbliaryContainerMenu(id, inventory, false)));

    public static final Supplier<MenuType<BumbliaryContainerMenu>> ADVANCED_BUMBLIARY = MENU_TYPES.register(
            "advanced_bumbliary",
            () -> create((id, inventory, buffer) -> new BumbliaryContainerMenu(id, inventory, true)));

    private static final int[] HOPPER_SIZES = gregtech.engine.inventory.InventorySlotLayout.supportedSizes();
    private static final Map<Integer, Supplier<MenuType<HopperContainerMenu>>> BY_SIZE = new HashMap<>();

    public static void registerAll() {
        for (int n : HOPPER_SIZES)
            BY_SIZE.computeIfAbsent(
                    n,
                    size -> MENU_TYPES.register(
                            "hopper_" + size,
                            () -> create((id, inventory, buffer) -> new HopperContainerMenu(id, inventory, size))));
    }

    /** Return the MenuType matching a given slot count, or the closest supported size. */
    public static MenuType<HopperContainerMenu> forSlotCount(int n) {
        var exact = BY_SIZE.get(n);
        if (exact != null) return exact.get();
        for (int size : HOPPER_SIZES) if (size >= n) return BY_SIZE.get(size).get();
        return BY_SIZE.get(36).get();
    }

    /** All registered hopper MenuTypes for screen registration. */
    public static Iterable<Supplier<MenuType<HopperContainerMenu>>> allHopperTypes() {
        return BY_SIZE.values();
    }

    public static void register(DeferredRegistry.Binder binder) {
        binder.register(MENU_TYPES);
    }

    public static MenuType<HopperContainerMenu> storageForSlotCount(int size) {
        return switch (size) {
            case 15 -> STORAGE_15.get();
            case 36 -> STORAGE_36.get();
            default -> throw new IllegalArgumentException("Unsupported storage size " + size);
        };
    }

    private static <T extends AbstractContainerMenu> MenuType<T> create(Mc.MenuFactory<T> factory) {
        return Mc.createMenuType(factory);
    }
}
