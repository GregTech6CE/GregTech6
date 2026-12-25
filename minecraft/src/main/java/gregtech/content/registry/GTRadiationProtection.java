package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.registry.ArmorMaterialBridge;
import gregtech.content.item.RadiationSuitItem;
import gregtech.engine.mod.GregTechIdentity;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.crafting.Ingredient;

public final class GTRadiationProtection {
    public static final Map<ArmorItem.Type, RegisteredItem<RadiationSuitItem>> SUIT = new LinkedHashMap<>();
    public static final Map<String, RegisteredItem<RadiationSuitItem>> ALL = new LinkedHashMap<>();
    public static final ArmorMaterialBridge.Handle MATERIAL = ArmorMaterialBridge.register(
            "radiation_suit",
            128,
            1,
            1,
            1,
            1,
            0,
            () -> Mc.sound(SoundEvents.ARMOR_EQUIP_LEATHER),
            () -> Ingredient.EMPTY,
            Mc.id(GregTechIdentity.MOD_ID, "radiation_suit"),
            0,
            0);

    private GTRadiationProtection() {}

    public static void register(ContentRegistrar registrar) {
        if (!ALL.isEmpty()) return;
        for (String family : gregtech.content.hazard.HazmatSuitCatalog.FAMILIES)
            for (var armorType : new ArmorItem.Type[] {
                ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS
            }) {
                String itemId = family + "_suit_" + armorType.getName();
                var item = registrar.item(REGISTRY_NAMESPACE, itemId, () -> new RadiationSuitItem(armorType, family));
                ALL.put(itemId, item);
                if (family.equals("radiation")) SUIT.put(armorType, item);
            }
    }
}
