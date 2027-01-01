package gregtech.content.material;

import gregtech.api.material.*;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.transport.*;
import gregtech.content.transport.TransportMaterialRules;
import gregtech.content.transport.fluid.FluidTransportDefinitions;
import gregtech.engine.machine.ItemPipeSpec;
import gregtech.engine.material.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Bind the actual native block items before material recovery recipes are created. */
public final class TransportMaterialCompositions {
    private TransportMaterialCompositions() {}

    private static final Set<Item> RECOVERY_ITEMS = Collections.newSetFromMap(new IdentityHashMap<>());

    public static Set<Item> recoveryItems() {
        return Collections.unmodifiableSet(RECOVERY_ITEMS);
    }

    private static void bind(String id, MaterialPrefix prefix, ItemComposition data) {
        String key = gregtech.engine.addon.AddonPipes.namespace(id) + ":" + id;
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(key));
        if (item == Items.AIR) throw new IllegalStateException("Missing native transport material item " + key);
        ItemMaterialRegistry.registerDeclared(item, data);
        RECOVERY_ITEMS.add(item);
        if (prefix != null) {
            ItemMaterialForms.register(item, prefix, data.material());
            ResourceLocation itemId = ResourceLocation.parse(key);
            gregtech.content.registry.GTItems.bind(
                    prefix, data.material(), new gregtech.content.registry.RegisteredItem<>(itemId, () -> item));
        }
    }

    public static int register() {
        for (var spec : FluidTransportDefinitions.pipes())
            bind(spec.id(), TransportMaterialRules.prefix(spec.size()), TransportMaterialRules.pipe(spec));
        for (var mat : ItemPipeCatalog.mats())
            for (var size : ItemPipeSpec.ItemPipeSize.values()) {
                String id = size.id(mat.idSuffix());
                bind(
                        id,
                        TransportMaterialRules.prefix(size),
                        TransportMaterialRules.pipe(
                                ItemPipeSpec.of(id, mat.material(), size, mat.stepSize(), mat.invSize(), true)));
            }
        for (var spec : FluidTransportDefinitions.tanks())
            TransportMaterialRules.tank(spec).ifPresent(data -> bind(spec.id(), null, data));
        TransportMaterialRules.logisticsComponents().forEach((id, data) -> {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("gt6ce:" + id));
            if (item == Items.AIR) throw new IllegalStateException("Missing logistics component " + id);
            ItemMaterialRegistry.registerDeclared(item, data);
        });
        var logistics = gregtech.content.transport.fluid.LogisticsTankSpec.spec();
        bind(logistics.id(), null, TransportMaterialRules.tank(logistics).orElseThrow());
        return RECOVERY_ITEMS.size();
    }
}
