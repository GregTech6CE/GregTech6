package gregtech.content.registry;

import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.ElectricToolPowerUnitItem;
import gregtech.content.tool.ElectricToolCatalog;
import java.util.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tiers;

/** Electric tool and shared power-unit creation and registration shared by both platforms. */
public final class GTElectricItems {

    private GTElectricItems() {}

    public static final String POWER_UNIT_LV_ID = "electric_tool_power_unit_lv";
    public static final String POWER_UNIT_MV_ID = "electric_tool_power_unit_mv";
    public static final String POWER_UNIT_HV_ID = "electric_tool_power_unit_hv";

    private static final Map<String, RegisteredItem<ElectricToolItem>> BY_ID = new LinkedHashMap<>();
    private static final Map<Integer, RegisteredItem<ElectricToolItem>> POWER_UNITS = new LinkedHashMap<>();
    public static RegisteredItem<ElectricToolItem> ELECTRIC_DRILL,
            ELECTRIC_CHAINSAW,
            ELECTRIC_WRENCH,
            ELECTRIC_SCREWDRIVER,
            ELECTRIC_TOOL_POWER_UNIT_LV,
            ELECTRIC_TOOL_POWER_UNIT_MV,
            ELECTRIC_TOOL_POWER_UNIT_HV;

    /** All registered electric tool items including the 3 shared LV/MV/HV power units. */
    public static List<RegisteredItem<ElectricToolItem>> all() {
        var combined = new ArrayList<RegisteredItem<ElectricToolItem>>(BY_ID.size() + POWER_UNITS.size());
        combined.addAll(BY_ID.values());
        combined.addAll(POWER_UNITS.values());
        return List.copyOf(combined);
    }

    /** The 15 concrete functional electric tool items. */
    public static List<RegisteredItem<ElectricToolItem>> tools() {
        return List.copyOf(BY_ID.values());
    }

    /** The 3 shared LV/MV/HV modular power-unit items. */
    public static List<RegisteredItem<ElectricToolItem>> powerUnits() {
        return List.copyOf(POWER_UNITS.values());
    }

    public static ElectricToolItem powerUnit(int tier) {
        var entry = POWER_UNITS.get(tier);
        if (entry == null) throw new IllegalArgumentException("Unknown electric tool power unit tier: " + tier);
        return entry.get();
    }

    public static ElectricToolItem get(String id) {
        var tool = BY_ID.get(id);
        if (tool != null) return tool.get();
        return switch (id) {
            case POWER_UNIT_LV_ID -> powerUnit(1);
            case POWER_UNIT_MV_ID -> powerUnit(2);
            case POWER_UNIT_HV_ID -> powerUnit(3);
            default -> throw new IllegalArgumentException("Unknown electric tool id: " + id);
        };
    }

    public static void register(ContentRegistrar registrar) {
        if (!BY_ID.isEmpty() || !POWER_UNITS.isEmpty()) {
            throw new IllegalStateException("Electric tools registered twice");
        }
        for (var spec : ElectricToolCatalog.ALL)
            BY_ID.put(
                    spec.id(),
                    registrar.item(
                            gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE,
                            spec.id(),
                            () -> new ElectricToolItem(
                                    spec.name(),
                                    Tiers.IRON,
                                    spec.capacity(),
                                    spec.tier(),
                                    spec.energyPerUse(),
                                    new Item.Properties().stacksTo(1))));
        registerPowerUnit(registrar, 1, POWER_UNIT_LV_ID);
        registerPowerUnit(registrar, 2, POWER_UNIT_MV_ID);
        registerPowerUnit(registrar, 3, POWER_UNIT_HV_ID);
        ELECTRIC_DRILL = BY_ID.get("electric_drill");
        ELECTRIC_CHAINSAW = BY_ID.get("electric_chainsaw");
        ELECTRIC_WRENCH = BY_ID.get("electric_wrench");
        ELECTRIC_SCREWDRIVER = BY_ID.get("electric_screwdriver");
        ELECTRIC_TOOL_POWER_UNIT_LV = POWER_UNITS.get(1);
        ELECTRIC_TOOL_POWER_UNIT_MV = POWER_UNITS.get(2);
        ELECTRIC_TOOL_POWER_UNIT_HV = POWER_UNITS.get(3);
    }

    private static void registerPowerUnit(ContentRegistrar registrar, int tier, String id) {
        POWER_UNITS.put(
                tier,
                registrar.item(
                        gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE,
                        id,
                        () -> new ElectricToolPowerUnitItem(tier, new Item.Properties().stacksTo(1))));
    }
}
