package gregtech.content.item;

import gregtech.api.energy.EnergyType;
import gregtech.api.energy.GTVoltageTiers;
import gregtech.api.material.*;
import gregtech.content.tool.ElectricChainsawHarvest;
import gregtech.content.tool.ElectricJackHammerHarvest;
import gregtech.content.tool.ElectricUtilityHarvest;
import gregtech.content.tool.ElectricWrenchHarvest;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;

import gregtech.engine.energy.item.IItemEnergy;
import gregtech.engine.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.content.data.GregTechTags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import gregtech.content.tool.ElectricToolWear;
import gregtech.platform.Mc;

/** GT6 electric tool base — stores EU and consumes power on use. */

public class ElectricToolItem extends TieredItem implements IItemEnergy, gregtech.engine.tool.PoweredToolItem {

    public static final String KEY_BATTERY = "gt.battery";
    public static final String KEY_CAPACITY = "gt.capacity";
    public static final String KEY_CHARGE = "gt.charge";
    public static final String KEY_JACKHAMMER_NO_ORES = "gt.jackhammer_no_ores";

    private final long capacity;
    private final int tier;
    private final long energyPerUse;
    private final String toolName;

    @Override public boolean isFoil(ItemStack stack) { return false; }
    @Override public boolean isEnchantable(ItemStack stack) { return false; }
    @Override public int getEnchantmentValue() { return 0; }
    @Override public boolean isBookEnchantable(ItemStack stack, ItemStack book) { return false; }
//? if >=1.21.1 {
    /*@Override public boolean supportsEnchantment(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) { return false; }
*///?} else {
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack, net.minecraft.world.item.enchantment.Enchantment enchantment) { return false; }
//?}

    public ElectricToolItem(String toolName, Tier toolTier, long capacity, int tier, long energyPerUse, Properties properties) {
        super(toolTier, properties);
        this.toolName = toolName;
        this.capacity = capacity;
        this.tier = tier;
        this.energyPerUse = energyPerUse;
    }


    @Override public boolean canHarvest(ItemStack stack, BlockState state) {
        return toolName.equals("Wrench") && canHarvestPoweredBlock(stack, state);
    }

    @Override public float harvestSpeed(ItemStack stack) {
        return Math.max(Float.MIN_NORMAL, definition().speed() * headMaterial(stack).getToolSpeed());
    }

    public gregtech.content.tool.ElectricToolCatalog.Definition definition(){return gregtech.content.tool.ElectricToolCatalog.of(toolName,tier);}
    public String toolName() { return toolName; }
    public int energyTier() { return tier; }
    public long defaultCapacity() { return capacity; }
    public String tierName() { return new String[] {"ulv", "lv", "mv", "hv"}[tier]; }
    public long tierVoltage() { return GTVoltageTiers.tierVoltage(tier); }
    public String handleMaterialName() { return new String[] {"", "Orange", "Red", "Blue"}[tier]; }
    public boolean isPowerUnitItem() { return false; }

    /** Bare item stack with no head and no battery installed. */
    public ItemStack emptyChassis() {
        return new ItemStack(this);
    }

    public boolean hasHead(ItemStack stack) {
        return hasHead(StackData.read(stack));
    }

    public boolean hasHead(@javax.annotation.Nullable CompoundTag data) {
        return readHead(data) != null;
    }

    @javax.annotation.Nullable
    public gregtech.api.material.GTMaterial readHead(@javax.annotation.Nullable CompoundTag data) {
        if (isPowerUnitItem()) return null;
        var head = GTToolHelper.getHead(data);
        return head != null && head.isValid() ? head : null;
    }

    @javax.annotation.Nullable
    public ChemicalBatteryItem batteryItem(ItemStack stack) {
        return readBatteryItem(StackData.read(stack));
    }

    @javax.annotation.Nullable
    private ChemicalBatteryItem readBatteryItem(@javax.annotation.Nullable CompoundTag tag) {
        if (tag == null) return null;
        String raw = tag.getString(KEY_BATTERY);
        if (raw.isEmpty()) return null;
        var id = net.minecraft.resources.ResourceLocation.tryParse(raw);
        if (id == null) return null;
        var item = Mc.item(id);
        if (item instanceof ChemicalBatteryItem battery
                && battery.spec().energyType() == GregTechTags.Energy.EU
                && battery.spec().tier() == tier) {
            return battery;
        }
        return null;
    }

    public boolean hasBattery(ItemStack stack) {
        return batteryItem(stack) != null;
    }

    public boolean hasBatteryOrCapacity(ItemStack stack) {
        return getEnergyCapacity(stack, GregTechTags.Energy.EU) > 0;
    }

    public int harvestQuality(ItemStack stack) {
        return headMaterial(stack).getToolQuality() + definition().quality();
    }

    public boolean hasNativeHarvestRules() {
        var id = Mc.itemId(this);
        return getClass() == ElectricToolItem.class
                && id != null && id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE);
    }

    @Override public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (GTToolHelper.isInstantHarvestTarget(state)) return GTToolHelper.INSTANT_HARVEST_SPEED;
        return canHarvestPoweredBlock(stack, state) ? harvestSpeed(stack) : 0.0F;
    }

    @Override public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return GTToolHelper.isInstantHarvestTarget(state) || canHarvestPoweredBlock(stack, state);
    }

    private boolean canHarvestPoweredBlock(ItemStack stack, BlockState state) {
        boolean target = switch (toolName) {
            case "Wrench" -> ElectricWrenchHarvest.target(state);
            case "Chainsaw" -> ElectricChainsawHarvest.target(state);
            case "JackHammer" -> ElectricJackHammerHarvest.target(state, isJackHammerNoOresMode(stack));
            default -> ElectricUtilityHarvest.target(this, state);
        };
        return target
                && (toolName.equals("Wrench") ? canInteract(stack) : isPoweredUsable(stack))
                && harvestQuality(stack) >= GTToolHelper.requiredHarvestLevel(state);
    }

    @Override public boolean mineBlock(ItemStack stack, Level level, net.minecraft.world.level.block.state.BlockState state,
                                       BlockPos pos, net.minecraft.world.entity.LivingEntity user) {
        if (!level.isClientSide && !GTToolHelper.isInstantHarvestTarget(state)
                && (toolName.equals("Wrench") || toolName.equals("Chainsaw") || toolName.equals("Mining Drill")
                        || toolName.equals("JackHammer") || toolName.equals("BuzzSaw") || toolName.equals("Trimmer"))
                && isPoweredUsable(stack)) {
            float hardness=state.getDestroySpeed(level,pos);
            if (hardness>0) consumeInteractionEnergy(stack,(long)Math.ceil(definition().blockCost()*hardness),user);
        }
        return true;
    }

    /** Only the two currently implemented machine-click tool identities. Drill is not a pickaxe. */
    @javax.annotation.Nullable
    public gregtech.engine.tool.GTToolType interactionType(ItemStack stack) {
        return switch (toolName) {
            case "Wrench" -> monkeyWrenchMode(stack) ? gregtech.engine.tool.GTToolType.MONKEY_WRENCH
                    : gregtech.engine.tool.GTToolType.WRENCH;
            case "Drill" -> gregtech.engine.tool.GTToolType.HAND_DRILL;
            case "Chainsaw","BuzzSaw" -> gregtech.engine.tool.GTToolType.SAW;
            case "Trimmer" -> gregtech.engine.tool.GTToolType.BRANCH_CUTTER;
            case "Screwdriver" -> gregtech.engine.tool.GTToolType.SCREWDRIVER;
            default -> null;
        };
    }

    public boolean monkeyWrenchMode(ItemStack stack) {

        return toolName.equals("Wrench") && StackData.getBoolean(stack,"gt.monkey_wrench",false);

    }

    public boolean isJackHammerNoOresMode(ItemStack stack) {
        return toolName.equals("JackHammer") && StackData.getBoolean(stack, KEY_JACKHAMMER_NO_ORES, false);
    }

    public static String jackHammerModeKey(boolean noOres) {
        return noOres
                ? "tooltip.gt6ce.electric_jackhammer.mode.no_ores"
                : "tooltip.gt6ce.electric_jackhammer.mode.normal";
    }

    /** GT6 switch behavior follows the tool click and ignores foreign block entities. */
    @Override public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        var player = context.getPlayer();
        var stack = context.getItemInHand();
        if (toolName.equals("JackHammer")) {
            if (!canUseAction(stack, player, false)) return net.minecraft.world.InteractionResult.PASS;
            if (player != null && player.isShiftKeyDown()) {
                var level = context.getLevel();
                var pos = context.getClickedPos();
                if (!player.mayBuild() || !level.mayInteract(player, pos)) {
                    return net.minecraft.world.InteractionResult.FAIL;
                }
                if (level.getBlockEntity(pos) != null) return net.minecraft.world.InteractionResult.PASS;
                if (!level.isClientSide) {
                    boolean nextNoOres = !isJackHammerNoOresMode(stack);
                    StackData.putBoolean(stack, KEY_JACKHAMMER_NO_ORES, nextNoOres);
                    player.getInventory().setChanged();
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable(jackHammerModeKey(nextNoOres)), true);
                }
                return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
            }
            var plugged = gregtech.content.item.behavior.BehaviorPlugLeak.use(context);
            return plugged.consumesAction()
                    ? plugged
                    : gregtech.content.item.behavior.BehaviorPlaceWoodworkingSupplies.placeTorch(context, true);
        }
        if (toolName.equals("Mining Drill")) {
            if (!canUseAction(stack, player, false)) return net.minecraft.world.InteractionResult.PASS;
            var plugged = gregtech.content.item.behavior.BehaviorPlugLeak.use(context);
            return plugged.consumesAction()
                    ? plugged
                    : gregtech.content.item.behavior.BehaviorPlaceWoodworkingSupplies.placeTorch(context, true);
        }
        if (toolName.equals("Chainsaw")) {
            return canUseAction(stack, player, false)
                    ? gregtech.content.item.behavior.BehaviorPlaceWoodworkingSupplies.use(context)
                    : net.minecraft.world.InteractionResult.PASS;
        }
        if (toolName.equals("Screwdriver") && player != null && player.isShiftKeyDown() && isPoweredUsable(stack)) {
            var level = context.getLevel();
            var pos = context.getClickedPos();
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof gregtech.engine.tool.ScrewdriverUseTarget target) {
                var hit = new net.minecraft.world.phys.BlockHitResult(context.getClickLocation(),
                        context.getClickedFace(), pos, context.isInside());
                return target.useScrewdriver(state, level, pos, player, context.getHand(), hit);
            }
        }
        if (!toolName.equals("Wrench") || player == null || !player.isShiftKeyDown() || !isPoweredUsable(stack))
            return net.minecraft.world.InteractionResult.PASS;
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return net.minecraft.world.InteractionResult.FAIL;
        var state = level.getBlockState(pos);

        var key = Mc.blockId(state.getBlock());

        boolean ownBlock = key != null && key.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE);
        // Sneaking skips Block.use. Give the machine's existing tool handling first chance.
        if (ownBlock) {
            var hit = new net.minecraft.world.phys.BlockHitResult(context.getClickLocation(),
                    context.getClickedFace(), pos, context.isInside());

            var result = Mc.useBlock(state, stack, level, pos, player, context.getHand(), hit);

            if (result != net.minecraft.world.InteractionResult.PASS) return result;
        } else if (level.getBlockEntity(pos) != null) return net.minecraft.world.InteractionResult.PASS;
        if (!level.isClientSide) {

            StackData.putBoolean(stack,"gt.monkey_wrench",!monkeyWrenchMode(stack));

            player.getInventory().setChanged();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(monkeyWrenchMode(stack)
                    ? "item.gt6ce.tool.monkey_wrench" : "item.gt6ce.tool.wrench"), true);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }


    // Overrides IForgeItem#onBlockStartBreak on 1.20.1; invoked via PoweredToolHarvestEvents on 1.21.1.
    public boolean onBlockStartBreak(ItemStack stack, BlockPos pos, net.minecraft.world.entity.player.Player player) {

        return toolName.equals("Chainsaw")
                && gregtech.content.tool.ElectricChainsawHarvest.convertDrops(this,stack,pos,player)
                || gregtech.content.tool.ElectricUtilityHarvest.trim(this,stack,pos,player);
    }

    public boolean canInteract(ItemStack stack) {
        return interactionType(stack) != null && isPoweredUsable(stack);
    }

    public boolean hasUsableAssembly(ItemStack stack) {
        if (stack.getCount() != 1) return false;
        var data = StackData.read(stack);
        var head = readHead(data);
        return head != null && readEnergyCapacity(data) > 0 && !ElectricToolWear.broken(this, head, data);
    }

    public boolean canUseAction(
            ItemStack stack,
            @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity user,
            boolean requireEnergyPerUse) {
        if (stack.getCount() != 1) return false;
        var data = StackData.read(stack);
        var head = readHead(data);
        if (head == null || ElectricToolWear.broken(this, head, data)) return false;
        long capacity = readEnergyCapacity(data);
        if (capacity <= 0) return false;
        if (user instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().instabuild) {
            return true;
        }
        long stored = readEnergyStored(data, capacity);
        return requireEnergyPerUse ? stored >= energyPerUse : stored > 0;
    }

    public boolean isPoweredUsable(ItemStack stack) {
        return isPoweredUsable(stack, StackData.read(stack));
    }

    public boolean isPoweredUsable(ItemStack stack, @javax.annotation.Nullable CompoundTag data) {
        if (stack.getCount() != 1) return false;
        var head = readHead(data);
        if (head == null || ElectricToolWear.broken(this, head, data)) return false;
        long capacity = readEnergyCapacity(data);
        return capacity > 0 && readEnergyStored(data, capacity) > 0;
    }

    /** GT6 MultiItemTool.onLeftClickEntity: unpowered or headless electric tools cannot melee-attack. */
    @Override
    public boolean onLeftClickEntity(
            ItemStack stack,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.entity.Entity entity) {
        return !isPoweredUsable(stack);
    }

    /** GT6 Behavior_Tool -> MultiItemTool.doDamage -> EnergyStat.useEnergy.
     * A successful click may consume the last partial charge; the next click is disabled. */
    public void consumeInteractionEnergy(ItemStack stack, long amount,
                                         @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity user) {
        if (amount <= 0 || !isPoweredUsable(stack)
                || user instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().instabuild) return;
        long stored = getEnergyStored(stack, GregTechTags.Energy.EU);

        long remaining = stored - Math.min(stored, amount);
        StackData.update(stack, tag -> {
            if (remaining > 0) tag.putLong(KEY_CHARGE, remaining);
            else tag.remove(KEY_CHARGE);
        });

        applyWear(stack, amount, user);
        if (!isPoweredUsable(stack)) gregtech.engine.tool.GTToolEnchantments.suspend(stack);
        if (user instanceof net.minecraft.world.entity.player.Player player) player.getInventory().setChanged();
    }

    private void applyWear(ItemStack stack, long amount, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity user) {
        var random = user == null ? net.minecraft.util.RandomSource.create() : user.getRandom();
        ElectricToolWear.apply(this, stack, amount, random::nextInt);
        if (user != null && !user.level().isClientSide) finishBrokenTool(stack, user);
    }

    /** Copies recorded battery identity, capacity, and stored charge onto another same-tier chassis. */
    public void copyBatteryStateFrom(ElectricToolItem sourceItem, ItemStack source, ItemStack target) {
        var sourceBattery = sourceItem.batteryItem(source);
        var batteryId = sourceBattery == null ? null : Mc.itemId(sourceBattery);
        long configuredCapacity = sourceItem.getEnergyCapacity(source, GregTechTags.Energy.EU);
        long storedCharge = sourceItem.getEnergyStored(source, GregTechTags.Energy.EU);
        if (batteryId == null && configuredCapacity <= 0 && storedCharge <= 0) return;
        StackData.update(target, tag -> {
            if (batteryId != null) tag.putString(KEY_BATTERY, batteryId.toString());
            if (configuredCapacity > 0) tag.putLong(KEY_CAPACITY, configuredCapacity);
            if (storedCharge > 0) tag.putLong(KEY_CHARGE, storedCharge);
            else tag.remove(KEY_CHARGE);
        });
    }

    /** Strips a worn-out head and its material enchantments while keeping the chassis and battery intact. */
    public ItemStack stripBrokenHead(ItemStack stack) {
        gregtech.engine.tool.GTToolEnchantments.clear(stack);
        StackData.update(stack, tag -> {
            tag.remove(GTToolHelper.ROOT);
            tag.remove("gt.monkey_wrench");
            tag.remove(KEY_JACKHAMMER_NO_ORES);
        });
        GTToolHelper.clearToolAttributes(stack);
        return stack;
    }

    /**
     * Strips a worn-out head and returns a clean canonical empty chassis carrying the same battery,
     * remaining EU, custom name, and any non-material enchantments/curses.
     */
    public ItemStack normalizedHeadless(ItemStack stack) {
        var carrier = gregtech.content.tool.ElectricToolAssembly.canonicalChassisItemFor(this);
        var canonical = carrier.emptyChassis();
        carrier.copyBatteryStateFrom(this, stack, canonical);
        Mc.copyCustomName(stack, canonical);
        var stripped = stack.copyWithCount(1);
        gregtech.engine.tool.GTToolEnchantments.clear(stripped);
        gregtech.engine.stack.EnchantmentCompat.copyAll(stripped, canonical);
        return canonical;
    }

    /** Installs or replaces the tool head, resetting wear and recomputing material enchantments. */
    public ItemStack installHead(ItemStack stack, gregtech.api.material.GTMaterial material) {
        if (!gregtech.content.tool.ElectricToolAssembly.validMaterial(material))
            throw new IllegalArgumentException("Invalid electric tool material: " + material);
        gregtech.engine.tool.GTToolEnchantments.clear(stack);
        return GTToolHelper.write(
                stack,
                material,
                gregtech.engine.material.GTMaterialRegistry.get(definition().handleMaterial()));
    }

    /** Installs or replaces a same-tier EU battery with the given initial charge. */
    public void installBattery(ItemStack stack, ChemicalBatteryItem battery, long charge) {
        if (battery.spec().energyType() != GregTechTags.Energy.EU || battery.spec().tier() != tier)
            throw new IllegalArgumentException(
                    "Incompatible battery tier for " + toolName + " (" + tierName() + ")");
        var batteryId = Mc.itemId(battery);
        long clamped = Math.max(0L, Math.min(battery.spec().capacity(), charge));
        StackData.update(stack, tag -> {
            if (batteryId != null) tag.putString(KEY_BATTERY, batteryId.toString());
            tag.putLong(KEY_CAPACITY, battery.spec().capacity());
            if (clamped > 0) tag.putLong(KEY_CHARGE, clamped);
            else tag.remove(KEY_CHARGE);
        });
        gregtech.engine.tool.GTToolEnchantments.applyCurrent(stack);
    }

    private void finishBrokenTool(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
        if (stack.getCount() != 1 || !hasHead(stack) || !ElectricToolWear.broken(this, stack)
                || user instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().instabuild) return;
        var scraps = gregtech.content.registry.GTItems.getStack(gregtech.content.data.MaterialPrefix.scrapGt,
                headMaterial(stack), 1 + user.getRandom().nextInt(ElectricToolWear.scrapRandomBound(this)));
        boolean replacedSlot = false;
        if (user instanceof net.minecraft.world.entity.player.Player player) {
            var inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i) == stack) {
                    inv.setItem(i, normalizedHeadless(stack));
                    replacedSlot = true;
                    break;
                }
            }
        }
        if (!replacedSlot) {
            stripBrokenHead(stack);
        }
        if (user instanceof net.minecraft.world.entity.player.Player player) {
            if (!scraps.isEmpty() && !player.addItem(scraps)) player.drop(scraps, false);
            player.getInventory().setChanged();
        } else if (!scraps.isEmpty()) {
            user.spawnAtLocation(scraps);
        }
    }

    @Override public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity,
                                         int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);

        if (!level.isClientSide) {
            if (!StackData.hasCustomData(stack)) return;
            CompoundTag data = StackData.read(stack);
            if (data == null) return;
            var head = readHead(data);
            boolean hasHead = head != null;
            boolean broken = hasHead && ElectricToolWear.broken(this, head, data);
            long capacity = readEnergyCapacity(data);
            long stored = capacity > 0 ? readEnergyStored(data, capacity) : 0L;
            boolean poweredUsable = stack.getCount() == 1 && hasHead && capacity > 0 && !broken && stored > 0L;
            gregtech.engine.tool.GTToolEnchantments.applyElectricTick(
                    stack, level.registryAccess(), data, hasHead, poweredUsable);
            if (broken && entity instanceof net.minecraft.world.entity.LivingEntity user) {
                finishBrokenTool(stack, user);
            }
        }
    }

    /** Constructs an uncharged tool with explicit capacity (retained for legacy-shape tests and defaults). */
    public ItemStack assembled(gregtech.api.material.GTMaterial material, long batteryCapacity) {
        if (!gregtech.content.tool.ElectricToolAssembly.validMaterial(material) || batteryCapacity <= 0)
            throw new IllegalArgumentException("Invalid electric tool material/capacity");
        var result = installHead(emptyChassis(), material);
        StackData.update(result, tag -> tag.putLong(KEY_CAPACITY, batteryCapacity));
        return result;
    }

    /** Constructs an assembled tool with a concrete same-tier battery and initial charge. */
    public ItemStack assembled(gregtech.api.material.GTMaterial material, ChemicalBatteryItem battery, long charge) {
        var result = installHead(emptyChassis(), material);
        installBattery(result, battery, charge);
        return result;
    }

    /** Creative/viewer convenience: a fully charged tool with the given head material and capacity. */
    public ItemStack assembledCharged(gregtech.api.material.GTMaterial material, long batteryCapacity) {
        ItemStack result = assembled(material, batteryCapacity);
        StackData.update(result, tag -> tag.putLong(KEY_CHARGE, batteryCapacity));
        gregtech.engine.tool.GTToolEnchantments.applyCurrent(result);
        return result;
    }

    /** Creative/viewer convenience: a fully charged tool backed by a concrete same-tier battery. */
    public ItemStack assembledCharged(gregtech.api.material.GTMaterial material, ChemicalBatteryItem battery) {
        return assembled(material, battery, battery.spec().capacity());
    }

    public gregtech.api.material.GTMaterial headMaterial(ItemStack stack) {
        var head=gregtech.engine.tool.GTToolHelper.getHead(stack);
        return head!=null && head.isValid() ? head : gregtech.content.material.Materials.Steel;
    }

    public int tint(ItemStack stack,int layer) {
        if (layer==1) return headMaterial(stack).getColor();
        if (layer==0) {
            var handle=gregtech.engine.tool.GTToolHelper.getHandle(stack);
            return handle!=null && handle.isValid()?handle.getColor():gregtech.engine.material.GTMaterialRegistry.get(definition().handleMaterial()).getColor();
        }
        return 0xFFFFFF;
    }

    @Override public net.minecraft.network.chat.Component getName(ItemStack stack) {
        if (hasHead(stack)) {
            return net.minecraft.network.chat.Component.translatable("item.gt6ce.electric_tool.named",
                    MaterialPresentation.name(headMaterial(stack)), super.getName(stack));
        }
        var assembly = gregtech.content.tool.ElectricToolAssembly.byItem(this);
        var baseName = assembly != null && assembly.isPowerUnit()
                ? net.minecraft.network.chat.Component.translatable(
                        "item.gt6ce.electric_tool_power_unit_" + tierName())
                : super.getName(stack);
        return net.minecraft.network.chat.Component.translatable("item.gt6ce.electric_tool.empty", baseName);
    }

    public boolean hasEnergyForUse(ItemStack stack) {
        return hasUsableAssembly(stack) && getEnergyStored(stack, GregTechTags.Energy.EU) >= energyPerUse;
    }

    @Override public net.minecraft.world.InteractionResult onItemUseFirst(ItemStack stack,
            net.minecraft.world.item.context.UseOnContext context) {
        if (toolName.equals("Mixer")&&context.getClickedFace()==net.minecraft.core.Direction.UP&&context.getLevel().getBlockEntity(context.getClickedPos()) instanceof gregtech.content.blockentity.tool.ProcessingToolBlockEntity bowl){if (!context.getLevel().isClientSide&&bowl.processMixer(context.getPlayer(),stack))return net.minecraft.world.InteractionResult.SUCCESS;return net.minecraft.world.InteractionResult.PASS;}
        return toolName.equals("Drill") && hasUsableAssembly(stack)
                ? gregtech.content.item.behavior.BehaviorPlaceDynamite.use(this, stack, context)
                : net.minecraft.world.InteractionResult.PASS;
    }


//? if >=1.21.1 {
/*    @Override public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
*///?} else {
    @Override public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level level,
//?}

            java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {

        long energyCapacity = getEnergyCapacity(stack, GregTechTags.Energy.EU);
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_tool.energy",
                getEnergyStored(stack, GregTechTags.Energy.EU), energyCapacity));
        var installedBattery = batteryItem(stack);
        if (installedBattery != null) {
            tooltip.add(net.minecraft.network.chat.Component.translatable(
                    "tooltip.gt6ce.electric_tool.battery", installedBattery.getDescription())
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        } else if (energyCapacity <= 0) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_tool.no_battery")
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_tool.tier",tierName().toUpperCase(java.util.Locale.ROOT),tierVoltage()));
        boolean hasHeadInstalled = hasHead(stack);
        var assembly = gregtech.content.tool.ElectricToolAssembly.byItem(this);
        if (hasHeadInstalled || (!isPowerUnitItem() && (assembly == null || !assembly.isPowerUnit()))) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_tool.use."+toolName.replace(" ","_").toLowerCase(java.util.Locale.ROOT)));
        }
        if (hasHeadInstalled) {
            long maximum = ElectricToolWear.maximum(this, stack);
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.tool_durability",
                    Math.max(0, maximum - ElectricToolWear.damage(stack)), maximum));
        } else {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_tool.no_head")
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        if (hasHeadInstalled && toolName.equals("Wrench")) {
            tooltip.add(net.minecraft.network.chat.Component.translatable(monkeyWrenchMode(stack)
                    ? "item.gt6ce.tool.monkey_wrench" : "item.gt6ce.tool.wrench"));
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_wrench.switch"));
        }
        if (hasHeadInstalled && toolName.equals("JackHammer")) {
            tooltip.add(net.minecraft.network.chat.Component.translatable(
                    jackHammerModeKey(isJackHammerNoOresMode(stack))));
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.electric_jackhammer.switch"));
        }
        if (toolName.equals("Drill")) tooltip.add(net.minecraft.network.chat.Component.translatable("gt.behaviour.placedynamite"));
    }

    public boolean consumeEnergy(ItemStack stack) {
        return consumeEnergy(stack, null);
    }

    public boolean consumeEnergy(ItemStack stack, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity user) {
        if (!canUseAction(stack, user, true)) return false;
        if (user instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().instabuild) return true;
        long stored = getEnergyStored(stack, GregTechTags.Energy.EU);

        long remaining = stored - energyPerUse;
        StackData.update(stack, tag -> {
            if (remaining > 0) tag.putLong(KEY_CHARGE, remaining);
            else tag.remove(KEY_CHARGE);
        });

        applyWear(stack, energyPerUse, user);
        if (!isPoweredUsable(stack)) gregtech.engine.tool.GTToolEnchantments.suspend(stack);
        return true;
    }

    @Override public boolean hurtEnemy(ItemStack stack,net.minecraft.world.entity.LivingEntity target,net.minecraft.world.entity.LivingEntity attacker){if (isPoweredUsable(stack))consumeInteractionEnergy(stack,definition().attackCost(),attacker);return true;}

//? if >=1.21.1 {
/*    @Override public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack){if (!isPoweredUsable(stack))return net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY;return net.minecraft.world.item.component.ItemAttributeModifiers.builder().add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,new net.minecraft.world.entity.ai.attributes.AttributeModifier(Mc.gregtechId("powered_tool_damage"),definition().damage()+headMaterial(stack).getToolQuality(),net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND).build().withTooltip(false);}
*///?} else {
    @Override public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot slot,ItemStack stack){if (slot!=net.minecraft.world.entity.EquipmentSlot.MAINHAND||!isPoweredUsable(stack))return com.google.common.collect.ImmutableMultimap.of();return com.google.common.collect.ImmutableMultimap.of(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,new net.minecraft.world.entity.ai.attributes.AttributeModifier(BASE_ATTACK_DAMAGE_UUID,"GT powered tool damage",definition().damage()+headMaterial(stack).getToolQuality(),net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));}
//?}


    // ── IItemEnergy ──────────────────────────────────────────────────────────

    @Override
    public boolean isEnergyType(ItemStack stack, EnergyType energyType) { return energyType == GregTechTags.Energy.EU; }

    @Override
    public long getEnergyCapacity(ItemStack stack, EnergyType energyType) {
        if (energyType != GregTechTags.Energy.EU) return 0;
        return readEnergyCapacity(StackData.read(stack));
    }

    private long readEnergyCapacity(@javax.annotation.Nullable CompoundTag tag) {
        if (tag == null) return 0L;
        long configured = tag.getLong(KEY_CAPACITY);
        if (configured > 0) return configured;
        var battery = readBatteryItem(tag);
        return battery != null ? battery.spec().capacity() : 0L;
    }

    @Override
    public long getEnergyStored(ItemStack stack, EnergyType energyType) {
        if (energyType != GregTechTags.Energy.EU) return 0;
        CompoundTag tag = StackData.read(stack);
        if (tag == null) return 0L;
        return readEnergyStored(tag, readEnergyCapacity(tag));
    }

    private static long readEnergyStored(@javax.annotation.Nullable CompoundTag tag, long capacity) {
        return tag != null && capacity > 0 ? Math.max(0L, Math.min(tag.getLong(KEY_CHARGE), capacity)) : 0L;
    }

    @Override public boolean canEnergyInjection(ItemStack stack, EnergyType type, long size) {
        long voltage = GTVoltageTiers.tierVoltage(tier);
        return stack.getCount() == 1
                && isEnergyType(stack, type)
                && getEnergyCapacity(stack, type) > 0
                && size >= voltage / 2
                && size <= voltage * 2;
    }
    @Override public boolean canEnergyExtraction(ItemStack stack, EnergyType type, long size) { return false; }

    @Override
    public long doEnergyInjection(EnergyType energyType, ItemStack stack, long size, long amount,
                                   Level level, BlockPos pos, boolean doInject) {
        if (amount <= 0 || size == Long.MIN_VALUE || !canEnergyInjection(stack,energyType,Math.abs(size))) return 0;
        size = Math.abs(size);
        long stored=getEnergyStored(stack,energyType);
        long space = getEnergyCapacity(stack,energyType) - stored;
        if (space <= 0) return 0;
        long accepted = Math.min(Math.min(64, amount), Math.max(1, space / size));
        if (doInject && accepted > 0) {
            long charge = stored + Math.min(space, accepted * size);
            StackData.update(stack, tag -> tag.putLong(KEY_CHARGE, charge));
            gregtech.engine.tool.GTToolEnchantments.apply(
                    stack,
                    level != null
                            ? level.registryAccess()
                            : gregtech.engine.stack.RegistryContext.currentActive());
        }
        return accepted;
    }

    @Override
    public long doEnergyExtraction(EnergyType energyType, ItemStack stack, long size, long amount,
                                    Level level, BlockPos pos, boolean doExtract) {
        // GT6 EnergyStat.makeTool has mCanDecharge=false; use consumes energy internally.
        return 0;
    }

    // ── Tooltip / Durability & Energy bars ───────────────────────────────────

    public static final int ENERGY_BAR_COLOR = 0x00AAFF;

    /**
     * Whether an assembled electric tool should display its GT6 dual bars (blue EU above, green-to-red
     * durability below). Brand-new 100%-charged/0-wear and 0-EU/0-wear stacks hide bars so creative
     * tabs, EMI entries, and REMI stack group icons stay clean.
     */
    public boolean showsDualBars(ItemStack stack) {
        if (!hasHead(stack)) return false;
        if (ElectricToolWear.damage(stack) > 0) return true;
        long stored = getEnergyStored(stack, GregTechTags.Energy.EU);
        long capacity = getEnergyCapacity(stack, GregTechTags.Energy.EU);
        return stored > 0 && (capacity <= 0 || stored < capacity);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        if (hasHead(stack)) {
            return showsDualBars(stack);
        }
        return getEnergyStored(stack, GregTechTags.Energy.EU) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        if (hasHead(stack)) {
            long max = ElectricToolWear.maximum(this, stack);
            if (max <= 0) return 0;
            long remaining = Math.max(0L, max - ElectricToolWear.damage(stack));
            return net.minecraft.util.Mth.clamp((int) Math.round(remaining * 13.0 / max), 0, 13);
        }
        long stored = getEnergyStored(stack, GregTechTags.Energy.EU);
        long actualCapacity = getEnergyCapacity(stack, GregTechTags.Energy.EU);
        return actualCapacity > 0
                ? net.minecraft.util.Mth.clamp((int) Math.round(stored * 13.0 / actualCapacity), 0, 13)
                : 0;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        if (hasHead(stack)) {
            long max = ElectricToolWear.maximum(this, stack);
            if (max <= 0) return 0xFF0000;
            float remaining = net.minecraft.util.Mth.clamp(
                    (float) Math.max(0L, max - ElectricToolWear.damage(stack)) / max, 0.0F, 1.0F);
            return net.minecraft.util.Mth.hsvToRgb(remaining / 3.0F, 1.0F, 1.0F);
        }
        return ENERGY_BAR_COLOR;
    }

    @Override
    public int getMaxDamage(ItemStack stack) { return 0; }

    /** Material wear lives in GT.ToolStats.k; TieredItem's vanilla durability flag must not leak. */
    @Override public boolean isDamageable(ItemStack stack) { return false; }

    @Override
    public boolean isDamaged(ItemStack stack) { return false; }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) { return false; }

    /** Electric tools track wear in GT.ToolStats.k and EU in NBT; vanilla grid repair must never combine them. */
    @Override
    public boolean isRepairable(ItemStack stack) { return false; }
}
